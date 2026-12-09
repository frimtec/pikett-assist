package com.github.frimtec.android.pikettassist.service.customstate;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

class ValueConverterTest {

  @ParameterizedTest
  @CsvSource(quoteCharacter = '`', value = {
      "`\"UP\"`, UP",
      "`\"\"`, ``",
      "`\" a, b \"`, ` a, b `",
      "3, 3",
      "1.5, 1.5",
      "1.50, 1.50",
      "-2e3, -2e3",
      "true, true",
      "false, false"
  })
  void textOfScalar(String json, String expected) {
    assertThat(ValueConverter.text(selected(json))).contains(expected);
    assertThat(ValueConverter.isStructure(selected(json))).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"a\":1}", "[]", "[1,2]"})
  void objectAndArrayAreStructures(String json) {
    assertThat(ValueConverter.text(selected(json))).isEmpty();
    assertThat(ValueConverter.isStructure(selected(json))).isTrue();
  }

  @Test
  void noValue() {
    assertThat(ValueConverter.text(Optional.empty())).isEmpty();
    assertThat(ValueConverter.isStructure(Optional.empty())).isFalse();
  }

  @ParameterizedTest
  @CsvSource(quoteCharacter = '`', value = {
      "`{value}`, 3, 3",
      "`{value} open`, 3, `3 open`",
      "`first: {value}`, INC-1, `first: INC-1`",
      "`{value}/{value}`, a, a/a",
      "`static`, 3, static",
      "``, 3, 3",
      "`{value}`, ``, ``",
      "`{VALUE} {value }`, 3, `{VALUE} {value }`",
      "`{value}`, `{value}`, `{value}`",
      "`{value:sentence}`, CLEARING_NORMAL, `Clearing normal`",
      "`State: {value:sentence} ({value})`, CLEARING_NORMAL, `State: Clearing normal (CLEARING_NORMAL)`",
      "`{value}`, `{value:sentence}`, `{value:sentence}`",
      "`{value:sentence}`, `{VALUE}`, `{value}`",
      "`{value:other} {value:SENTENCE}`, UP, `{value:other} {value:SENTENCE}`"
  })
  void format(String template, String value, String expected) {
    assertThat(ValueConverter.format(template, value)).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource(quoteCharacter = '`', value = {
      "CLEARING_NORMAL, `Clearing normal`",
      "UP, Up",
      "up, Up",
      "clearingNormal, Clearingnormal",
      "`END_OF_DAY, CLEARING_NORMAL`, `End of day, clearing normal`",
      "`_LEADING__DOUBLE_`, `Leading  double`",
      "INC-1, Inc-1",
      "3, 3",
      "ÄNDERUNG_OFFEN, `Änderung offen`",
      "``, ``",
      "`_`, ``"
  })
  void sentence(String value, String expected) {
    assertThat(ValueConverter.sentence(value)).isEqualTo(expected);
  }

  @Test
  void formatCutsSentenceTo60Characters() {
    assertThat(ValueConverter.format("{value:sentence}", "X_".repeat(40))).isEqualTo("X" + " x".repeat(29) + "…");
  }

  @Test
  void formatWithNullTemplate() {
    assertThat(ValueConverter.format(null, "3")).isEqualTo("3");
  }

  @Test
  void formatCutsTo60Characters() {
    assertThat(ValueConverter.format("{value}", "x".repeat(60))).isEqualTo("x".repeat(60));
    assertThat(ValueConverter.format("{value}", "x".repeat(61))).isEqualTo("x".repeat(59) + "…");
    assertThat(ValueConverter.format("{value} open incidents", "x".repeat(500))).isEqualTo("x".repeat(59) + "…");
    assertThat(ValueConverter.format("prefix {value}", "x".repeat(60))).isEqualTo("prefix " + "x".repeat(52) + "…");
  }

  @Test
  void formatCutsToTheGivenLength() {
    assertThat(ValueConverter.format("{value}", "x".repeat(40), 40)).isEqualTo("x".repeat(40));
    assertThat(ValueConverter.format("Service {value}", "x".repeat(40), 40)).isEqualTo("Service " + "x".repeat(31) + "…");
  }

  @Test
  void formatDoesNotCutSurrogatePair() {
    String smiley = "😀";

    assertThat(ValueConverter.format("{value}", "x".repeat(58) + smiley + "yy")).isEqualTo("x".repeat(58) + "…");
    assertThat(ValueConverter.format("{value}", "x".repeat(57) + smiley + "yy")).isEqualTo("x".repeat(57) + smiley + "…");
  }

  private static Optional<JsonElement> selected(String json) {
    return Optional.of(JsonParser.parseString(json));
  }
}
