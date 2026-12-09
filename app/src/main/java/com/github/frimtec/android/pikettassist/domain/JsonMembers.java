package com.github.frimtec.android.pikettassist.domain;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Tolerant readers for members of a JSON object: a missing or mistyped member yields the default.
 */
final class JsonMembers {

  private JsonMembers() {
  }

  /**
   * @return the object elements of the array member, other elements are skipped
   */
  static List<JsonObject> objects(JsonObject parent, String member) {
    JsonArray array = array(parent, member);
    List<JsonObject> objects = new ArrayList<>(array.size());
    for (JsonElement item : array) {
      if (item.isJsonObject()) {
        objects.add(item.getAsJsonObject());
      }
    }
    return objects;
  }

  /**
   * @return the primitive elements of the array member as text, other elements are skipped
   */
  static List<String> strings(JsonObject parent, String member) {
    JsonArray array = array(parent, member);
    List<String> strings = new ArrayList<>(array.size());
    for (JsonElement item : array) {
      if (item.isJsonPrimitive()) {
        strings.add(item.getAsString());
      }
    }
    return strings;
  }

  static String string(JsonObject object, String member, String defaultValue) {
    JsonElement element = object.get(member);
    return element != null && element.isJsonPrimitive() ? element.getAsString() : defaultValue;
  }

  static boolean bool(JsonObject object, String member, boolean defaultValue) {
    JsonElement element = object.get(member);
    return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean() ? element.getAsBoolean() : defaultValue;
  }

  static int integer(JsonObject object, String member, int defaultValue) {
    JsonElement element = object.get(member);
    if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
      return defaultValue;
    }
    double value = element.getAsDouble();
    if (Double.isNaN(value)) {
      return defaultValue;
    }
    return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
  }

  static <E extends Enum<E>> E enumValue(JsonObject object, String member, Function<String, E> valueOf, E defaultValue) {
    String name = string(object, member, "");
    if (name.isEmpty()) {
      return defaultValue;
    }
    try {
      return valueOf.apply(name);
    } catch (IllegalArgumentException e) {
      return defaultValue;
    }
  }

  private static JsonArray array(JsonObject parent, String member) {
    JsonElement element = parent.get(member);
    return element != null && element.isJsonArray() ? element.getAsJsonArray() : new JsonArray();
  }
}
