package com.github.frimtec.android.pikettassist.service.customstate;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;
import com.github.frimtec.android.pikettassist.domain.RuleOperator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Optional;

class RuleEvaluatorTest {

  @ParameterizedTest
  @CsvSource(quoteCharacter = '`', nullValues = "NO_VALUE", value = {
      // operator, operand, value, matches
      "EQUALS, UP, UP, true",
      "EQUALS, up, Up, true",
      "EQUALS, UP, DOWN, false",
      "EQUALS, UP, ` UP`, false",
      "EQUALS, ``, ``, true",
      "EQUALS, 3, 3, true",
      "EQUALS, 3, 3.0, false",
      "EQUALS, true, true, true",
      "EQUALS, UP, NO_VALUE, false",
      "EQUALS, ``, NO_VALUE, false",

      "NOT_EQUALS, UP, DOWN, true",
      "NOT_EQUALS, up, UP, false",
      "NOT_EQUALS, UP, ``, true",
      "NOT_EQUALS, UP, NO_VALUE, false",

      "MATCHES, DOWN|OUTAGE, OUTAGE, true",
      "MATCHES, DOWN|OUTAGE, DOWN, true",
      "MATCHES, DOWN|OUTAGE, down, false",
      "MATCHES, (?i)down, DOWN, true",
      "MATCHES, DOWN, SHUTDOWN, false",
      "MATCHES, .*DOWN, SHUTDOWN, true",
      "MATCHES, `[0-9]+`, 42, true",
      "MATCHES, `(unclosed`, `(unclosed`, false",
      "MATCHES, .*, NO_VALUE, false",

      "LT, 5, 4, true",
      "LT, 5, 5, false",
      "LT, 5, 6, false",
      "LE, 5, 5, true",
      "LE, 5, 5.0, true",
      "LE, 5, 5.01, false",
      "GT, 5, 6, true",
      "GT, 5, 5, false",
      "GT, 99, 1e2, true",
      "GT, -1, -0.5, true",
      "GT, 9, 10, true",
      "GE, 5, 5, true",
      "GE, 5.00, 5, true",
      "GE, 5, 4.999999999999999999999, false",
      "GE, ` 5 `, ` 5 `, true",
      "GE, 0, 1e999999, true",
      "LT, 5, four, false",
      "GT, 5, six, false",
      "GT, 5, ``, false",
      "GT, 5, true, false",
      "GT, five, 6, false",
      "GT, ``, 6, false",
      "GT, 5, NaN, false",
      "GT, 5, 0x10, false",
      "LT, 5, NO_VALUE, false",
      "LE, 5, NO_VALUE, false",
      "GT, 5, NO_VALUE, false",
      "GE, 5, NO_VALUE, false",

      "EXISTS, ``, UP, true",
      "EXISTS, ignored, ``, true",
      "EXISTS, ``, NO_VALUE, false",
      "NOT_EXISTS, ``, NO_VALUE, true",
      "NOT_EXISTS, ignored, NO_VALUE, true",
      "NOT_EXISTS, ``, UP, false",
      "NOT_EXISTS, ``, ``, false"
  })
  void operator(RuleOperator operator, String operand, String value, boolean matches) {
    List<Rule> rules = List.of(new Rule("", operator, operand, CardState.RED));

    CardState state = RuleEvaluator.evaluate(rules, rule -> Optional.ofNullable(value), CardState.GREEN);

    assertThat(state).isEqualTo(matches ? CardState.RED : CardState.GREEN);
  }

  @Test
  void firstMatchingRuleWins() {
    List<Rule> rules = List.of(
        new Rule("", RuleOperator.GE, "10", CardState.RED),
        new Rule("", RuleOperator.GE, "5", CardState.YELLOW),
        new Rule("", RuleOperator.GE, "0", CardState.GREEN)
    );

    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.of("12"), CardState.OFF)).isEqualTo(CardState.RED);
    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.of("7"), CardState.OFF)).isEqualTo(CardState.YELLOW);
    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.of("0"), CardState.OFF)).isEqualTo(CardState.GREEN);
    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.of("-1"), CardState.OFF)).isEqualTo(CardState.OFF);
  }

  @Test
  void ruleCanSetStateOff() {
    List<Rule> rules = List.of(new Rule("", RuleOperator.EQUALS, "MAINTENANCE", CardState.OFF));

    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.of("maintenance"), CardState.RED)).isEqualTo(CardState.OFF);
  }

  @ParameterizedTest
  @EnumSource(CardState.class)
  void defaultStateWithoutRules(CardState defaultState) {
    assertThat(RuleEvaluator.evaluate(List.of(), rule -> Optional.of("UP"), defaultState)).isEqualTo(defaultState);
    assertThat(RuleEvaluator.evaluate(List.of(), rule -> Optional.empty(), defaultState)).isEqualTo(defaultState);
  }

  @Test
  void ruleWithUnknownOperatorOrStateNeverMatches() {
    List<Rule> rules = List.of(
        new Rule("", null, "UP", CardState.RED),
        new Rule("", RuleOperator.EXISTS, "", null),
        new Rule("", null, "", null),
        new Rule("", RuleOperator.EQUALS, "UP", CardState.YELLOW)
    );

    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.of("UP"), CardState.GREEN)).isEqualTo(CardState.YELLOW);
    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.of("DOWN"), CardState.GREEN)).isEqualTo(CardState.GREEN);
    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.empty(), CardState.GREEN)).isEqualTo(CardState.GREEN);
  }

  @Test
  void overLongValueNeverMatchesRegex() {
    List<Rule> rules = List.of(new Rule("", RuleOperator.MATCHES, "x*", CardState.RED));

    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.of("x".repeat(256)), CardState.GREEN)).isEqualTo(CardState.RED);
    assertThat(RuleEvaluator.evaluate(rules, rule -> Optional.of("x".repeat(257)), CardState.GREEN)).isEqualTo(CardState.GREEN);
  }

  @Test
  void overLongValueStillMatchesOtherOperators() {
    String value = "x".repeat(257);

    assertThat(RuleEvaluator.evaluate(List.of(new Rule("", RuleOperator.EQUALS, value, CardState.RED)), rule -> Optional.of(value), CardState.GREEN))
        .isEqualTo(CardState.RED);
    assertThat(RuleEvaluator.evaluate(List.of(new Rule("", RuleOperator.EXISTS, "", CardState.RED)), rule -> Optional.of(value), CardState.GREEN))
        .isEqualTo(CardState.RED);
  }
}
