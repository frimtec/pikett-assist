package com.github.frimtec.android.pikettassist.service.customstate;

import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult.Status;
import com.google.gson.JsonElement;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Maps the parsed JSON response of a custom state card to its card result.
 */
public class CardMapper {

  /**
   * @param card       card definition
   * @param response   parsed response body
   * @param httpStatus HTTP status of the response
   * @param fetchedAt  time of the fetch
   * @return the mapped result, or a {@link Status#NO_VALUE} failure for a mapping error
   */
  public CustomStateCardResult map(CustomStateCard card, JsonElement response, int httpStatus, Instant fetchedAt) {
    boolean valueConfigured = !card.valuePath().isEmpty();
    Optional<JsonElement> value = valueConfigured ? select(card.valuePath(), response) : Optional.empty();
    // selection per path, rules sharing a path select it once
    Map<String, Optional<JsonElement>> ruleValues = new HashMap<>();
    ruleValues.put(card.valuePath(), value);
    card.rules().forEach(rule -> ruleValues.computeIfAbsent(card.effectivePath(rule), path -> select(path, response)));

    Optional<String> valueText = ValueConverter.text(value);
    boolean anyStructure = ruleValues.values().stream().anyMatch(ValueConverter::isStructure);
    // a missing value is fine as long as a rule path selects something
    boolean nothingSelected = valueConfigured && valueText.isEmpty() && card.rules().stream()
        .map(rule -> ruleValues.get(card.effectivePath(rule)))
        .allMatch(ruleValue -> ValueConverter.text(ruleValue).isEmpty());
    if (anyStructure || nothingSelected) {
      CardState errorState = card.errorState() != null ? card.errorState() : CustomStateCard.ERROR_STATE_DEFAULT;
      return CustomStateCardResult.failure(Status.NO_VALUE, httpStatus, errorState, fetchedAt);
    }

    CardState defaultState = card.defaultState() != null ? card.defaultState() : CustomStateCard.DEFAULT_STATE_DEFAULT;
    return new CustomStateCardResult(
        Status.OK,
        httpStatus,
        titleText(card, response),
        valueConfigured ? valueText.map(text -> ValueConverter.format(card.valueFormat(), text)).orElse(null) : "",
        detailText(card, response),
        RuleEvaluator.evaluate(card.rules(), rule -> ValueConverter.text(ruleValues.get(card.effectivePath(rule))), defaultState),
        link(card, response),
        fetchedAt
    );
  }

  /**
   * Like the second line, the title never causes a mapping error. Without a usable value the card keeps its
   * configured title.
   */
  private static String titleText(CustomStateCard card, JsonElement response) {
    if (card.titlePath().isEmpty()) {
      return null;
    }
    return ValueConverter.text(select(card.titlePath(), response))
        .map(text -> ValueConverter.format(card.titleFormat(), text, CustomStateCard.TITLE_MAX_LENGTH).trim())
        .filter(text -> !text.isEmpty())
        .orElse(null);
  }

  private static String detailText(CustomStateCard card, JsonElement response) {
    if (card.detailPath().isEmpty()) {
      return null;
    }
    return ValueConverter.text(select(card.detailPath(), response))
        .map(text -> ValueConverter.format(card.detailFormat(), text))
        .filter(text -> !text.isEmpty())
        .orElse(null);
  }

  private static String link(CustomStateCard card, JsonElement response) {
    if (!card.linkPath().isEmpty()) {
      Optional<String> link = ValueConverter.text(select(card.linkPath(), response))
          .map(String::trim)
          .filter(CustomStateCardValidator::isWebUrl);
      if (link.isPresent()) {
        return link.get();
      }
    }
    String linkUrl = card.linkUrl().trim();
    return CustomStateCardValidator.isWebUrl(linkUrl) ? linkUrl : null;
  }

  /**
   * A malformed path (definition not saved through the editor) is handled like a path that does not resolve.
   */
  private static Optional<JsonElement> select(String path, JsonElement response) {
    if (path.isEmpty()) {
      return Optional.empty();
    }
    try {
      return FieldPath.parse(path).select(response);
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
