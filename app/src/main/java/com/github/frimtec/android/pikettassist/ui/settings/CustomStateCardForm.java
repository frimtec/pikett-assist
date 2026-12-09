package com.github.frimtec.android.pikettassist.ui.settings;

import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.DEFAULT_STATE_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.ERROR_STATE_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.FORMAT_PLACEHOLDER;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.ICON_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.REFRESH_SECONDS_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_DEFAULT;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TITLE_MAX_LENGTH;

import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;
import com.github.frimtec.android.pikettassist.domain.CustomStateCards;
import com.github.frimtec.android.pikettassist.domain.RuleOperator;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * State of the card editor form, and the list operations of the card list.
 * No Android types, so the logic of the settings screens is unit tested here.
 * <p>
 * The form differs from {@link CustomStateCard} in the numeric fields, which hold the text as typed.
 */
public record CustomStateCardForm(
    String id,
    String title,
    String titlePath,
    String titleFormat,
    CardIcon icon,
    boolean enabled,
    boolean onCallOnly,
    String url,
    List<Header> headers,
    String timeoutSeconds,
    String refreshSeconds,
    String valuePath,
    String valueFormat,
    String detailPath,
    String detailFormat,
    List<Rule> rules,
    CardState defaultState,
    CardState errorState,
    String linkPath,
    String linkUrl
) {

  /**
   * Maximum length of the response body shown by the test action.
   */
  public static final int MAX_BODY_LENGTH = 4096;

  /**
   * Value of a numeric field that is not a number. Below every allowed range, so the validator reports it.
   */
  static final int NOT_A_NUMBER = 0;

  private static final String ELLIPSIS = "…";
  private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

  public CustomStateCardForm {
    id = nullToEmpty(id);
    title = nullToEmpty(title);
    titlePath = nullToEmpty(titlePath);
    titleFormat = nullToEmpty(titleFormat);
    url = nullToEmpty(url);
    headers = headers == null ? List.of() : List.copyOf(headers);
    timeoutSeconds = nullToEmpty(timeoutSeconds);
    refreshSeconds = nullToEmpty(refreshSeconds);
    valuePath = nullToEmpty(valuePath);
    valueFormat = nullToEmpty(valueFormat);
    detailPath = nullToEmpty(detailPath);
    detailFormat = nullToEmpty(detailFormat);
    rules = rules == null ? List.of() : List.copyOf(rules);
    linkPath = nullToEmpty(linkPath);
    linkUrl = nullToEmpty(linkUrl);
  }

  /**
   * @return the form of a new card with the defaults of all fields
   */
  public static CustomStateCardForm newCard(String id) {
    return new CustomStateCardForm(
        id,
        "",
        "",
        FORMAT_PLACEHOLDER,
        ICON_DEFAULT,
        true,
        false,
        "",
        List.of(),
        String.valueOf(TIMEOUT_SECONDS_DEFAULT),
        String.valueOf(REFRESH_SECONDS_DEFAULT),
        "",
        FORMAT_PLACEHOLDER,
        "",
        FORMAT_PLACEHOLDER,
        List.of(),
        DEFAULT_STATE_DEFAULT,
        ERROR_STATE_DEFAULT,
        "",
        ""
    );
  }

  /**
   * @param template card parsed from a catalog template
   * @param id       id of the new card
   * @return the form of a new card prefilled with the template
   */
  public static CustomStateCardForm ofTemplate(CustomStateCard template, String id) {
    CustomStateCardForm form = of(template);
    return new CustomStateCardForm(
        id,
        form.title(),
        form.titlePath(),
        form.titleFormat(),
        form.icon(),
        form.enabled(),
        form.onCallOnly(),
        form.url(),
        form.headers(),
        form.timeoutSeconds(),
        form.refreshSeconds(),
        form.valuePath(),
        form.valueFormat(),
        form.detailPath(),
        form.detailFormat(),
        form.rules(),
        form.defaultState(),
        form.errorState(),
        form.linkPath(),
        form.linkUrl()
    );
  }

  public static CustomStateCardForm of(CustomStateCard card) {
    return new CustomStateCardForm(
        card.id(),
        card.title(),
        card.titlePath(),
        card.titleFormat(),
        card.icon() != null ? card.icon() : ICON_DEFAULT,
        card.enabled(),
        card.onCallOnly(),
        card.url(),
        card.headers(),
        String.valueOf(card.timeoutSeconds()),
        String.valueOf(card.refreshSeconds()),
        card.valuePath(),
        card.valueFormat(),
        card.detailPath(),
        card.detailFormat(),
        card.rules(),
        card.defaultState() != null ? card.defaultState() : DEFAULT_STATE_DEFAULT,
        card.errorState() != null ? card.errorState() : ERROR_STATE_DEFAULT,
        card.linkPath(),
        card.linkUrl()
    );
  }

  /**
   * @return the card definition of this form. It is not validated: a numeric field that is not a number
   * becomes {@link #NOT_A_NUMBER}, which the validator rejects.
   */
  public CustomStateCard toCard() {
    return new CustomStateCard(
        id,
        title.trim(),
        titlePath.trim(),
        titleFormat.isEmpty() ? FORMAT_PLACEHOLDER : titleFormat,
        icon != null ? icon : ICON_DEFAULT,
        enabled,
        onCallOnly,
        url.trim(),
        headers.stream()
            .filter(header -> !isEmpty(header))
            .map(header -> new Header(header.name().trim(), header.value()))
            .collect(Collectors.toList()),
        number(timeoutSeconds),
        number(refreshSeconds),
        valuePath.trim(),
        valueFormat.isEmpty() ? FORMAT_PLACEHOLDER : valueFormat,
        detailPath.trim(),
        detailFormat.isEmpty() ? FORMAT_PLACEHOLDER : detailFormat,
        rules.stream()
            .map(rule -> new Rule(rule.path().trim(), rule.operator(), rule.operand(), rule.state()))
            .collect(Collectors.toList()),
        defaultState != null ? defaultState : DEFAULT_STATE_DEFAULT,
        errorState != null ? errorState : ERROR_STATE_DEFAULT,
        linkPath.trim(),
        linkUrl.trim()
    );
  }

  /**
   * @return true for a header row without any input. Such rows are not part of the card definition.
   */
  public static boolean isEmpty(Header header) {
    return header.name().isBlank() && header.value().isEmpty();
  }

  /**
   * @return a rule for a new row of the editor
   */
  public static Rule newRule() {
    return new Rule("", RuleOperator.EQUALS, "", CardState.GREEN);
  }

  public static Optional<CustomStateCard> find(List<CustomStateCard> cards, String id) {
    return cards.stream().filter(card -> card.id().equals(id)).findFirst();
  }

  /**
   * @return true if another card can be added
   */
  public static boolean canAdd(List<CustomStateCard> cards) {
    return cards.size() < CustomStateCards.MAX_CARDS;
  }

  /**
   * Replaces the card with the same id, or appends the card if there is none and the limit is not reached.
   */
  public static List<CustomStateCard> save(List<CustomStateCard> cards, CustomStateCard card) {
    List<CustomStateCard> result = new ArrayList<>(cards);
    int index = indexOf(cards, card.id());
    if (index >= 0) {
      result.set(index, card);
    } else if (canAdd(cards)) {
      result.add(card);
    }
    return result;
  }

  public static List<CustomStateCard> delete(List<CustomStateCard> cards, String id) {
    return cards.stream().filter(card -> !card.id().equals(id)).collect(Collectors.toList());
  }

  public static boolean canMoveUp(List<CustomStateCard> cards, String id) {
    return indexOf(cards, id) > 0;
  }

  public static boolean canMoveDown(List<CustomStateCard> cards, String id) {
    int index = indexOf(cards, id);
    return index >= 0 && index < cards.size() - 1;
  }

  public static List<CustomStateCard> moveUp(List<CustomStateCard> cards, String id) {
    return canMoveUp(cards, id) ? swap(cards, indexOf(cards, id), -1) : new ArrayList<>(cards);
  }

  public static List<CustomStateCard> moveDown(List<CustomStateCard> cards, String id) {
    return canMoveDown(cards, id) ? swap(cards, indexOf(cards, id), 1) : new ArrayList<>(cards);
  }

  /**
   * @param size   number of rows
   * @param index  row to move
   * @param offset -1 to move the row up, 1 to move it down
   * @return true if the row can be moved by the offset without leaving the list
   */
  public static boolean canMove(int size, int index, int offset) {
    int target = index + offset;
    return index >= 0 && index < size && target >= 0 && target < size;
  }

  /**
   * Inserts a copy of the card after the original. The list is unchanged if the card is unknown
   * or the limit is reached.
   *
   * @param newId       id of the copy
   * @param titleSuffix appended to the title of the copy. The title is shortened so that the suffix fits.
   */
  public static List<CustomStateCard> duplicate(List<CustomStateCard> cards, String id, String newId, String titleSuffix) {
    List<CustomStateCard> result = new ArrayList<>(cards);
    int index = indexOf(cards, id);
    if (index < 0 || !canAdd(cards)) {
      return result;
    }
    CustomStateCard original = cards.get(index);
    result.add(index + 1, new CustomStateCard(
        newId,
        duplicateTitle(original.title(), titleSuffix),
        original.titlePath(),
        original.titleFormat(),
        original.icon(),
        original.enabled(),
        original.onCallOnly(),
        original.url(),
        original.headers(),
        original.timeoutSeconds(),
        original.refreshSeconds(),
        original.valuePath(),
        original.valueFormat(),
        original.detailPath(),
        original.detailFormat(),
        original.rules(),
        original.defaultState(),
        original.errorState(),
        original.linkPath(),
        original.linkUrl()
    ));
    return result;
  }

  public static List<CustomStateCard> setEnabled(List<CustomStateCard> cards, String id, boolean enabled) {
    return cards.stream()
        .map(card -> card.id().equals(id) ? withEnabled(card, enabled) : card)
        .collect(Collectors.toList());
  }

  /**
   * @return the host of the URL for the card list, the URL itself if it has no host
   */
  public static String host(String url) {
    String trimmed = url.trim();
    try {
      String host = new URI(trimmed).getHost();
      return host != null && !host.isEmpty() ? host : trimmed;
    } catch (URISyntaxException e) {
      return trimmed;
    }
  }

  /**
   * @param body response body, null if there is none
   * @return the body for display: a JSON object or array is pretty-printed, anything else is taken as is.
   * Cut to {@link #MAX_BODY_LENGTH} characters with an ellipsis. Empty if there is no body.
   */
  public static String prettyBody(String body) {
    if (body == null) {
      return "";
    }
    String text = body.trim();
    if (text.startsWith("{") || text.startsWith("[")) {
      try {
        text = PRETTY_GSON.toJson(JsonParser.parseString(text));
      } catch (JsonParseException e) {
        // shown as received
      }
    }
    return text.length() > MAX_BODY_LENGTH ? text.substring(0, MAX_BODY_LENGTH) + ELLIPSIS : text;
  }

  private static String duplicateTitle(String title, String suffix) {
    if (suffix.length() >= TITLE_MAX_LENGTH) {
      return title;
    }
    int maxLength = TITLE_MAX_LENGTH - suffix.length();
    String base = title.length() > maxLength ? title.substring(0, maxLength).trim() : title;
    return base + suffix;
  }

  private static CustomStateCard withEnabled(CustomStateCard card, boolean enabled) {
    return new CustomStateCard(
        card.id(),
        card.title(),
        card.titlePath(),
        card.titleFormat(),
        card.icon(),
        enabled,
        card.onCallOnly(),
        card.url(),
        card.headers(),
        card.timeoutSeconds(),
        card.refreshSeconds(),
        card.valuePath(),
        card.valueFormat(),
        card.detailPath(),
        card.detailFormat(),
        card.rules(),
        card.defaultState(),
        card.errorState(),
        card.linkPath(),
        card.linkUrl()
    );
  }

  private static List<CustomStateCard> swap(List<CustomStateCard> cards, int index, int offset) {
    List<CustomStateCard> result = new ArrayList<>(cards);
    result.set(index, cards.get(index + offset));
    result.set(index + offset, cards.get(index));
    return result;
  }

  private static int indexOf(List<CustomStateCard> cards, String id) {
    for (int i = 0; i < cards.size(); i++) {
      if (cards.get(i).id().equals(id)) {
        return i;
      }
    }
    return -1;
  }

  private static int number(String text) {
    try {
      return Integer.parseInt(text.trim());
    } catch (NumberFormatException e) {
      return NOT_A_NUMBER;
    }
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}
