package com.github.frimtec.android.pikettassist.domain;

import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.DEFAULT_STATE_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.ERROR_STATE_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.FORMAT_PLACEHOLDER;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.ICON_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.MAX_HEADERS;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.MAX_RULES;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.REFRESH_SECONDS_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.REFRESH_SECONDS_MAX;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.REFRESH_SECONDS_MIN;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_MAX;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_MIN;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TITLE_MAX_LENGTH;
import static com.github.frimtec.android.pikettassist.domain.JsonMembers.bool;
import static com.github.frimtec.android.pikettassist.domain.JsonMembers.enumValue;
import static com.github.frimtec.android.pikettassist.domain.JsonMembers.integer;
import static com.github.frimtec.android.pikettassist.domain.JsonMembers.objects;
import static com.github.frimtec.android.pikettassist.domain.JsonMembers.string;

import android.util.Log;

import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;
import com.github.frimtec.android.pikettassist.util.GsonHelper;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Persisted document of all custom state card definitions:
 * <pre>{ "version": 1, "cards": [ ... ] }</pre>
 * Reading is tolerant: unknown members are ignored, missing or mistyped members
 * get their default, unknown enum values fall back, and limits are enforced.
 */
public final class CustomStateCards {

  public static final int VERSION = 1;
  public static final int MAX_CARDS = 10;

  private static final String TAG = "CustomStateCards";

  private static final String MEMBER_VERSION = "version";
  private static final String MEMBER_CARDS = "cards";

  private CustomStateCards() {
  }

  public static String toJson(List<CustomStateCard> cards) {
    JsonObject document = new JsonObject();
    document.addProperty(MEMBER_VERSION, VERSION);
    document.add(MEMBER_CARDS, GsonHelper.GSON.toJsonTree(cards));
    return GsonHelper.GSON.toJson(document);
  }

  /**
   * @param json persisted document, may be null or empty
   * @return the normalized card definitions, empty if there are none or the document cannot be read
   */
  public static List<CustomStateCard> parse(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      JsonElement root = JsonParser.parseString(json);
      if (!root.isJsonObject()) {
        // content is not logged on purpose, it can contain tokens
        Log.w(TAG, "Card definitions ignored: document is not a JSON object");
        return List.of();
      }
      List<CustomStateCard> cards = new ArrayList<>();
      Set<String> ids = new HashSet<>();
      for (JsonObject cardObject : objects(root.getAsJsonObject(), MEMBER_CARDS)) {
        if (cards.size() == MAX_CARDS) {
          break;
        }
        parseCard(cardObject)
            .filter(card -> ids.add(card.id()))
            .ifPresent(cards::add);
      }
      return List.copyOf(cards);
    } catch (JsonParseException e) {
      // exception message is not logged on purpose, it can contain document content
      Log.w(TAG, "Card definitions ignored: document cannot be parsed");
      return List.of();
    }
  }

  /**
   * Header values can be tokens. They are part of the settings export in plain text.
   *
   * @return true if at least one card, enabled or not, has a request header
   */
  public static boolean containsHeaders(List<CustomStateCard> cards) {
    return cards.stream().anyMatch(card -> !card.headers().isEmpty());
  }

  /**
   * Parses the card of a catalog template with the same defaults and limits as a persisted card.
   * The template has no id and no enabled flag, and its header values are dropped: secrets never come from a template.
   *
   * @param card  the <code>card</code> object of the template
   * @param newId id of the new card
   * @return the new, enabled card, empty if the template has no title or no URL
   */
  public static Optional<CustomStateCard> parseTemplateCard(JsonObject card, String newId) {
    return parseCard(card, newId).map(parsed -> new CustomStateCard(
        parsed.id(),
        parsed.title(),
        parsed.titlePath(),
        parsed.titleFormat(),
        parsed.icon(),
        true,
        parsed.onCallOnly(),
        parsed.url(),
        parsed.headers().stream().map(header -> new Header(header.name(), "")).collect(Collectors.toList()),
        parsed.timeoutSeconds(),
        parsed.refreshSeconds(),
        parsed.valuePath(),
        parsed.valueFormat(),
        parsed.detailPath(),
        parsed.detailFormat(),
        parsed.rules(),
        parsed.defaultState(),
        parsed.errorState(),
        parsed.linkPath(),
        parsed.linkUrl()
    ));
  }

  private static Optional<CustomStateCard> parseCard(JsonObject card) {
    return parseCard(card, string(card, "id", ""));
  }

  private static Optional<CustomStateCard> parseCard(JsonObject card, String cardId) {
    String id = cardId == null ? "" : cardId.trim();
    String title = string(card, "title", "").trim();
    String url = string(card, "url", "").trim();
    if (id.isEmpty() || title.isEmpty() || url.isEmpty()) {
      return Optional.empty();
    }
    CardState errorState = enumValue(card, "errorState", CardState::valueOf, ERROR_STATE_DEFAULT);
    return Optional.of(new CustomStateCard(
        id,
        title.length() > TITLE_MAX_LENGTH ? title.substring(0, TITLE_MAX_LENGTH) : title,
        string(card, "titlePath", "").trim(),
        format(card, "titleFormat"),
        enumValue(card, "icon", CardIcon::valueOf, ICON_DEFAULT),
        bool(card, "enabled", true),
        bool(card, "onCallOnly", false),
        url,
        parseHeaders(card),
        clamp(integer(card, "timeoutSeconds", TIMEOUT_SECONDS_DEFAULT), TIMEOUT_SECONDS_MIN, TIMEOUT_SECONDS_MAX),
        clamp(integer(card, "refreshSeconds", REFRESH_SECONDS_DEFAULT), REFRESH_SECONDS_MIN, REFRESH_SECONDS_MAX),
        string(card, "valuePath", "").trim(),
        format(card, "valueFormat"),
        string(card, "detailPath", "").trim(),
        format(card, "detailFormat"),
        parseRules(card),
        enumValue(card, "defaultState", CardState::valueOf, DEFAULT_STATE_DEFAULT),
        errorState == CardState.GREEN ? ERROR_STATE_DEFAULT : errorState,
        string(card, "linkPath", "").trim(),
        string(card, "linkUrl", "").trim()
    ));
  }

  private static List<Header> parseHeaders(JsonObject card) {
    List<Header> headers = new ArrayList<>();
    for (JsonObject header : objects(card, "headers")) {
      if (headers.size() == MAX_HEADERS) {
        break;
      }
      String name = string(header, "name", "").trim();
      if (!name.isEmpty()) {
        headers.add(new Header(name, string(header, "value", "")));
      }
    }
    return headers;
  }

  private static List<Rule> parseRules(JsonObject card) {
    List<Rule> rules = new ArrayList<>();
    for (JsonObject rule : objects(card, "rules")) {
      if (rules.size() == MAX_RULES) {
        break;
      }
      rules.add(new Rule(
          string(rule, "path", "").trim(),
          enumValue(rule, "operator", RuleOperator::valueOf, null),
          string(rule, "operand", ""),
          enumValue(rule, "state", CardState::valueOf, null)
      ));
    }
    return rules;
  }

  private static String format(JsonObject object, String member) {
    String format = string(object, member, "");
    return format.isEmpty() ? FORMAT_PLACEHOLDER : format;
  }

  private static int clamp(int value, int min, int max) {
    return Math.max(min, Math.min(max, value));
  }
}
