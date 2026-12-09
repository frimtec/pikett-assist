package com.github.frimtec.android.pikettassist.service.customstate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

class FieldPathTest {

  private static final JsonElement RESPONSE = JsonParser.parseString("""
      {
        "status": "UP",
        "incidents": {
          "open": 3,
          "items": [ { "id": "INC-1", "url": "https://example.org/inc/1" }, { "id": "INC-2" } ]
        },
        "a.b": { "c": true },
        "with space": 1.50,
        "it's": "quote",
        "back\\\\slash": "backslash",
        "": "empty name",
        "length": { "length": 7 },
        "matrix": [ [ 1, 2 ], [ 3 ] ],
        "services": [
          { "name": "api", "up": true, "tags": [ "prod", "eu" ] },
          { "name": "db", "up": false, "tags": [] },
          { "up": null, "tags": [ "test" ] }
        ],
        "empty": [],
        "nothing": null
      }
      """);

  static Stream<Arguments> resolvedPaths() {
    return Stream.of(
        Arguments.of("status", "\"UP\""),
        Arguments.of("  status ", "\"UP\""),
        Arguments.of("incidents.open", "3"),
        Arguments.of("incidents.items[0].url", "\"https://example.org/inc/1\""),
        Arguments.of("incidents.items[1].id", "\"INC-2\""),
        Arguments.of("incidents.items[-1].id", "\"INC-2\""),
        Arguments.of("incidents.items[-2].id", "\"INC-1\""),
        Arguments.of("incidents.items.length", "2"),
        Arguments.of("matrix[1][0]", "3"),
        Arguments.of("matrix[0].length", "2"),
        Arguments.of("matrix[0]", "[1,2]"),
        Arguments.of("['a.b'].c", "true"),
        Arguments.of("['a.b']", "{\"c\":true}"),
        Arguments.of("['with space']", "1.50"),
        Arguments.of("['it\\'s']", "\"quote\""),
        Arguments.of("['back\\\\slash']", "\"backslash\""),
        Arguments.of("['']", "\"empty name\""),
        Arguments.of("incidents['open']", "3"),
        Arguments.of("incidents['items'][0]['id']", "\"INC-1\""),
        Arguments.of("['incidents'].open", "3"),
        // an object member named length takes precedence over the element count
        Arguments.of("length.length", "7"),
        Arguments.of("['length'].length", "7"),
        // [*] selects a comma separated list, elements without a value are skipped
        Arguments.of("incidents.items[*].id", "\"INC-1, INC-2\""),
        Arguments.of("incidents.items[*].url", "\"https://example.org/inc/1\""),
        Arguments.of("incidents.items[*]['id']", "\"INC-1, INC-2\""),
        Arguments.of("services[*].name", "\"api, db\""),
        Arguments.of("services[*].up", "\"true, false\""),
        Arguments.of("services[*].tags[0]", "\"prod, test\""),
        Arguments.of("services[*].tags[*]", "\"prod, eu, test\""),
        Arguments.of("services[*].tags.length", "\"2, 0, 1\""),
        Arguments.of("matrix[*][*]", "\"1, 2, 3\""),
        Arguments.of("matrix[1][*]", "\"3\""),
        // an element that yields a structure selects it
        Arguments.of("matrix[*]", "[1,2]"),
        Arguments.of("incidents.items[*]", "{\"id\":\"INC-1\",\"url\":\"https://example.org/inc/1\"}")
    );
  }

  @ParameterizedTest
  @MethodSource("resolvedPaths")
  void selectResolves(String path, String expectedJson) {
    assertThat(FieldPath.parse(path).select(RESPONSE).map(JsonElement::toString)).contains(expectedJson);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "missing",
      "status.missing",
      "incidents.missing.id",
      "incidents.items[2]",
      "incidents.items[-3]",
      "incidents.items[-2147483648]",
      "incidents.items[2147483647]",
      "incidents[0]",
      "status[0]",
      "incidents.items.open",
      "nothing",
      "nothing.id",
      "nothing[0]",
      // length only counts on an array, as last segment, and unquoted
      "incidents.length",
      "status.length",
      "incidents.items.length.x",
      "incidents.items['length']",
      // [*] on an empty array, on a non-array, or without any value
      "empty[*]",
      "empty[*].name",
      "status[*]",
      "incidents[*]",
      "incidents.items[*].missing",
      "nothing[*]",
      "services[*].tags[5]"
  })
  void selectYieldsNoValue(String path) {
    assertThat(FieldPath.parse(path).select(RESPONSE)).isEmpty();
  }

  @Test
  void emptyPathSelectsRoot() {
    assertThat(FieldPath.parse("").select(RESPONSE)).containsSame(RESPONSE);
    assertThat(FieldPath.parse("  ").select(RESPONSE)).containsSame(RESPONSE);
    assertThat(FieldPath.parse(null).select(RESPONSE)).containsSame(RESPONSE);
    assertThat(FieldPath.parse("").select(JsonParser.parseString("42")).map(JsonElement::toString)).contains("42");
  }

  @Test
  void rootArray() {
    JsonElement array = JsonParser.parseString("[ \"a\", \"b\", \"c\" ]");

    assertThat(FieldPath.parse("[0]").select(array).map(JsonElement::toString)).contains("\"a\"");
    assertThat(FieldPath.parse("[-1]").select(array).map(JsonElement::toString)).contains("\"c\"");
    assertThat(FieldPath.parse("length").select(array).map(JsonElement::toString)).contains("3");
    assertThat(FieldPath.parse("[3]").select(array)).isEmpty();
    assertThat(FieldPath.parse("[*]").select(array).map(JsonElement::getAsString)).contains("a, b, c");
  }

  @Test
  void nullRootYieldsNoValue() {
    assertThat(FieldPath.parse("").select(JsonNull.INSTANCE)).isEmpty();
    assertThat(FieldPath.parse("a").select(JsonNull.INSTANCE)).isEmpty();
    assertThat(FieldPath.parse("a").select(null)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {
      ".",
      ".a",
      "a.",
      "a..b",
      "a.[0]",
      "a[",
      "a[]",
      "a[x]",
      "a[1",
      "a[1.5]",
      "a[--1]",
      "a[+1]",
      "a[ 1 ]",
      "a[99999999999]",
      "a[0]b",
      "a]",
      "a b",
      "a'b",
      "a\"b",
      "a['x]",
      "a['x'",
      "a['x",
      "a['",
      "a['x'].",
      "a['x\\n']",
      "a['x\\",
      "a[\"x\"]",
      "a['it's']",
      "a[*",
      "a[**]",
      "a[ *]",
      "a[*x]",
      "a[*]b"
  })
  void parseRejectsMalformedPath(String path) {
    assertThatThrownBy(() -> FieldPath.parse(path))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageStartingWith("Malformed field path at position ");
  }
}
