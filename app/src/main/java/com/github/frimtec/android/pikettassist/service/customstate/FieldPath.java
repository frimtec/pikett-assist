package com.github.frimtec.android.pikettassist.service.customstate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Minimal subset of JSON path that selects one value of a parsed JSON response:
 * <ul>
 *   <li>{@code name} selects an object member, segments are separated by {@code .}</li>
 *   <li>{@code [n]} selects an array element by zero-based index, {@code [-1]} the last element</li>
 *   <li>{@code [*]} applies the rest of the path to every array element and selects the texts of the results
 *   as a comma separated list. Elements without a value are skipped. An element that yields an object or an
 *   array selects that structure, an array without any value selects no value.</li>
 *   <li>{@code ['name']} selects a member whose name contains special characters
 *   ({@code \'} and {@code \\} are the escapes inside the quotes)</li>
 *   <li>{@code length} as the last segment on an array selects the element count</li>
 *   <li>the empty path selects the root value</li>
 * </ul>
 */
public final class FieldPath {

  /**
   * Separator of the texts selected with {@code [*]}.
   */
  public static final String LIST_SEPARATOR = ", ";

  private static final String LENGTH = "length";

  /**
   * @param name   member name, null for an index or wildcard segment
   * @param index  array index, only used for an index segment
   * @param quoted true if the member name was written as {@code ['name']}
   * @param all    true for the wildcard segment {@code [*]}
   */
  private record Segment(String name, int index, boolean quoted, boolean all) {

    boolean isIndex() {
      return name == null && !all;
    }
  }

  private final List<Segment> segments;

  private FieldPath(List<Segment> segments) {
    this.segments = List.copyOf(segments);
  }

  /**
   * @param path field path, leading and trailing whitespace is ignored, null counts as empty
   * @return the parsed path
   * @throws IllegalArgumentException if the path is malformed
   */
  public static FieldPath parse(String path) {
    String text = path == null ? "" : path.trim();
    List<Segment> segments = new ArrayList<>();
    int pos = 0;
    while (pos < text.length()) {
      char c = text.charAt(pos);
      if (c == '[') {
        pos = parseBracket(text, pos + 1, segments);
      } else {
        if (c == '.') {
          if (segments.isEmpty()) {
            throw malformed("name expected", pos);
          }
          pos++;
        } else if (!segments.isEmpty()) {
          throw malformed("'.' or '[' expected", pos);
        }
        pos = parseName(text, pos, segments);
      }
    }
    return new FieldPath(segments);
  }

  /**
   * @param root parsed JSON response
   * @return the selected value, empty if the path does not resolve or selects JSON null ("no value")
   */
  public Optional<JsonElement> select(JsonElement root) {
    JsonElement selected = select(root, 0);
    return isValue(selected) ? Optional.of(selected) : Optional.empty();
  }

  /**
   * @return the value selected by the segments from the given one on, null or JSON null for "no value"
   */
  private JsonElement select(JsonElement start, int from) {
    JsonElement current = start;
    for (int i = from; i < segments.size() && isValue(current); i++) {
      Segment segment = segments.get(i);
      if (segment.all()) {
        return list(current, i + 1);
      }
      current = segment.isIndex() ? element(current, segment.index()) : member(current, segment, i == segments.size() - 1);
    }
    return current;
  }

  private JsonElement list(JsonElement parent, int from) {
    if (!parent.isJsonArray()) {
      return null;
    }
    List<String> texts = new ArrayList<>();
    for (JsonElement element : parent.getAsJsonArray()) {
      JsonElement selected = select(element, from);
      if (!isValue(selected)) {
        continue;
      }
      if (!selected.isJsonPrimitive()) {
        // cannot be shown as text, like a structure selected without wildcard
        return selected;
      }
      texts.add(selected.getAsString());
    }
    return texts.isEmpty() ? null : new JsonPrimitive(String.join(LIST_SEPARATOR, texts));
  }

  private static boolean isValue(JsonElement element) {
    return element != null && !element.isJsonNull();
  }

  private static JsonElement member(JsonElement parent, Segment segment, boolean last) {
    if (parent.isJsonObject()) {
      return parent.getAsJsonObject().get(segment.name());
    }
    if (last && !segment.quoted() && LENGTH.equals(segment.name()) && parent.isJsonArray()) {
      return new JsonPrimitive(parent.getAsJsonArray().size());
    }
    return null;
  }

  private static JsonElement element(JsonElement parent, int index) {
    if (!parent.isJsonArray()) {
      return null;
    }
    JsonArray array = parent.getAsJsonArray();
    // long arithmetic: [-2147483648] must not overflow
    long position = index < 0 ? (long) array.size() + index : index;
    return position >= 0 && position < array.size() ? array.get((int) position) : null;
  }

  private static int parseName(String text, int start, List<Segment> segments) {
    int pos = start;
    while (pos < text.length() && text.charAt(pos) != '.' && text.charAt(pos) != '[') {
      char c = text.charAt(pos);
      if (c == ']' || c == '\'' || c == '"' || Character.isWhitespace(c)) {
        throw malformed("character not allowed in an unquoted name", pos);
      }
      pos++;
    }
    if (pos == start) {
      throw malformed("name expected", pos);
    }
    segments.add(new Segment(text.substring(start, pos), 0, false, false));
    return pos;
  }

  /**
   * @param start position after the opening bracket
   * @return position after the closing bracket
   */
  private static int parseBracket(String text, int start, List<Segment> segments) {
    if (start < text.length() && text.charAt(start) == '\'') {
      return parseQuotedName(text, start + 1, segments);
    }
    if (text.startsWith("*]", start)) {
      segments.add(new Segment(null, 0, false, true));
      return start + 2;
    }
    int end = text.indexOf(']', start);
    if (end < 0) {
      throw malformed("']' expected", text.length());
    }
    String number = text.substring(start, end);
    if (!number.matches("-?[0-9]+")) {
      throw malformed("index or quoted name expected", start);
    }
    try {
      segments.add(new Segment(null, Integer.parseInt(number), false, false));
    } catch (NumberFormatException e) {
      throw malformed("index out of range", start);
    }
    return end + 1;
  }

  /**
   * @param start position after the opening quote
   * @return position after the closing bracket
   */
  private static int parseQuotedName(String text, int start, List<Segment> segments) {
    StringBuilder name = new StringBuilder();
    int pos = start;
    while (pos < text.length() && text.charAt(pos) != '\'') {
      char c = text.charAt(pos);
      if (c == '\\') {
        pos++;
        if (pos == text.length() || text.charAt(pos) != '\'' && text.charAt(pos) != '\\') {
          throw malformed("only \\' and \\\\ are valid escapes", pos);
        }
        c = text.charAt(pos);
      }
      name.append(c);
      pos++;
    }
    if (pos + 1 >= text.length() || text.charAt(pos + 1) != ']') {
      throw malformed("\"']\" expected", Math.min(pos, text.length()));
    }
    segments.add(new Segment(name.toString(), 0, true, false));
    return pos + 2;
  }

  private static IllegalArgumentException malformed(String reason, int position) {
    return new IllegalArgumentException("Malformed field path at position " + position + ": " + reason);
  }
}
