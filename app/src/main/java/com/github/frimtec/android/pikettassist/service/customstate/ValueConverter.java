package com.github.frimtec.android.pikettassist.service.customstate;

import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.FORMAT_PLACEHOLDER;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.FORMAT_PLACEHOLDER_SENTENCE;

import com.google.gson.JsonElement;

import java.util.Locale;
import java.util.Optional;

/**
 * Converts a value selected by a {@link FieldPath} to card text.
 */
public final class ValueConverter {

  /**
   * Max length of a formatted card text, including the ellipsis.
   */
  public static final int TEXT_MAX_LENGTH = 60;

  private static final String ELLIPSIS = "…";

  private ValueConverter() {
  }

  /**
   * @param selected value selected by a field path, empty for "no value"
   * @return true if the value is an object or an array, which cannot be shown as text
   */
  public static boolean isStructure(Optional<JsonElement> selected) {
    return selected.filter(element -> element.isJsonObject() || element.isJsonArray()).isPresent();
  }

  /**
   * @param selected value selected by a field path, empty for "no value"
   * @return a string as is, a number or boolean as its JSON literal, empty for "no value", an object, or an array
   */
  public static Optional<String> text(Optional<JsonElement> selected) {
    return selected.filter(JsonElement::isJsonPrimitive).map(JsonElement::getAsString);
  }

  /**
   * @param template template with the placeholder <code>{value}</code>, an empty template is the placeholder alone
   * @param value    text that replaces the placeholder
   * @return the formatted text, cut to {@link #TEXT_MAX_LENGTH} characters with an ellipsis
   */
  public static String format(String template, String value) {
    return format(template, value, TEXT_MAX_LENGTH);
  }

  /**
   * @param template  template with the placeholders <code>{value}</code> (value as is) and
   *                  <code>{value:sentence}</code> (see {@link #sentence(String)}), an empty template is
   *                  <code>{value}</code> alone
   * @param value     text that replaces the placeholders
   * @param maxLength max length of the result including the ellipsis, at least 2
   * @return the formatted text, cut to max length characters with an ellipsis
   */
  public static String format(String template, String value, int maxLength) {
    String text = template == null || template.isEmpty() ? value : replacePlaceholders(template, value);
    if (text.length() <= maxLength) {
      return text;
    }
    int end = maxLength - ELLIPSIS.length();
    if (Character.isHighSurrogate(text.charAt(end - 1))) {
      // do not cut a surrogate pair in half
      end--;
    }
    return text.substring(0, end) + ELLIPSIS;
  }

  /**
   * Turns a technical constant into readable text: underscores become spaces, the text is lower-cased and its
   * first letter is capitalized, for example <code>CLEARING_NORMAL</code> becomes <code>Clearing normal</code>.
   *
   * @param value text to convert
   * @return the readable text
   */
  public static String sentence(String value) {
    String text = value.replace('_', ' ').trim().toLowerCase(Locale.ROOT);
    if (text.isEmpty()) {
      return text;
    }
    int firstLength = Character.charCount(text.codePointAt(0));
    return text.substring(0, firstLength).toUpperCase(Locale.ROOT) + text.substring(firstLength);
  }

  /**
   * Replaces the placeholders in one pass, so a value that contains a placeholder is not replaced again.
   */
  private static String replacePlaceholders(String template, String value) {
    StringBuilder text = new StringBuilder();
    int position = 0;
    while (position < template.length()) {
      if (template.startsWith(FORMAT_PLACEHOLDER, position)) {
        text.append(value);
        position += FORMAT_PLACEHOLDER.length();
      } else if (template.startsWith(FORMAT_PLACEHOLDER_SENTENCE, position)) {
        text.append(sentence(value));
        position += FORMAT_PLACEHOLDER_SENTENCE.length();
      } else {
        text.append(template.charAt(position));
        position++;
      }
    }
    return text.toString();
  }
}
