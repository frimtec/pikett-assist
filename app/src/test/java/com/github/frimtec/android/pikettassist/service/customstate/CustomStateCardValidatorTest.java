package com.github.frimtec.android.pikettassist.service.customstate;

import static com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.NO_INDEX;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;
import com.github.frimtec.android.pikettassist.domain.RuleOperator;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Field;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Reason;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Violation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.List;

class CustomStateCardValidatorTest {

  private final CustomStateCardValidator validator = new CustomStateCardValidator();

  @Test
  void validCard() {
    CustomStateCard card = card(
        "Monitoring",
        "https://monitoring.example.org/api/v1/summary?team=a",
        List.of(new Header("Authorization", "Bearer token"), new Header("X-Api-Key", "")),
        10,
        60,
        List.of(
            new Rule("", RuleOperator.EQUALS, "", CardState.GREEN),
            new Rule("", RuleOperator.MATCHES, "DOWN|OUTAGE", CardState.RED),
            new Rule("", RuleOperator.GE, " 3.5 ", CardState.YELLOW),
            new Rule("", RuleOperator.NOT_EXISTS, "ignored (", CardState.OFF)
        ),
        CardState.OFF,
        CardState.YELLOW,
        "http://dashboard.example.org"
    );

    assertThat(validator.validate(card)).isEmpty();
  }

  @Test
  void validMinimalCard() {
    assertThat(validator.validate(cardWithUrl("https://example.org"))).isEmpty();
  }

  @Test
  void titlePathMalformed() {
    CustomStateCard valid = cardWithTitlePath(" service.name ");
    CustomStateCard malformed = cardWithTitlePath("service.");

    assertThat(validator.validate(valid)).isEmpty();
    assertThat(validator.validate(malformed)).containsExactly(new Violation(Field.TITLE_PATH, Reason.INVALID_PATH));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "  "})
  void titleRequired(String title) {
    assertThat(validator.validate(cardWithTitle(title))).containsExactly(new Violation(Field.TITLE, Reason.REQUIRED));
  }

  @Test
  void titleTooLong() {
    assertThat(validator.validate(cardWithTitle("x".repeat(40)))).isEmpty();
    assertThat(validator.validate(cardWithTitle("x".repeat(41)))).containsExactly(new Violation(Field.TITLE, Reason.TOO_LONG));
  }

  @Test
  void urlRequired() {
    assertThat(validator.validate(cardWithUrl(" "))).containsExactly(new Violation(Field.URL, Reason.REQUIRED));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "http://example.org/api",
      "ftp://example.org/api",
      "example.org/api",
      "/api/v1",
      "https://",
      "https:///api",
      "https://exa mple.org",
      "file:///etc/hosts"
  })
  void urlMustBeAbsoluteHttps(String url) {
    assertThat(validator.validate(cardWithUrl(url))).containsExactly(new Violation(Field.URL, Reason.NOT_HTTPS_URL));
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://example.org", "HTTPS://example.org:8443/a/b?c=d", " https://example.org/api "})
  void urlValid(String url) {
    assertThat(validator.validate(cardWithUrl(url))).isEmpty();
  }

  @Test
  void headersTooMany() {
    assertThat(validator.validate(cardWithHeaders(Collections.nCopies(10, new Header("X-Key", "v"))))).isEmpty();
    assertThat(validator.validate(cardWithHeaders(Collections.nCopies(11, new Header("X-Key", "v")))))
        .containsExactly(new Violation(Field.HEADERS, Reason.TOO_MANY));
  }

  @Test
  void headerNameAndValue() {
    List<Header> headers = List.of(
        new Header("X-Key", "ok"),
        new Header(" ", "ok"),
        new Header("X Key", "ok"),
        new Header("X-Key:", "ok"),
        new Header("X-Key", "a\r\nX-Injected: b"),
        new Header("X-Key", "tab\tis fine")
    );

    assertThat(validator.validate(cardWithHeaders(headers))).containsExactly(
        new Violation(Field.HEADER_NAME, 1, Reason.REQUIRED),
        new Violation(Field.HEADER_NAME, 2, Reason.INVALID_HEADER_NAME),
        new Violation(Field.HEADER_NAME, 3, Reason.INVALID_HEADER_NAME),
        new Violation(Field.HEADER_VALUE, 4, Reason.INVALID_HEADER_VALUE)
    );
  }

  @ParameterizedTest
  @CsvSource({"1, true", "30, true", "0, false", "31, false", "-5, false"})
  void timeoutRange(int timeoutSeconds, boolean valid) {
    List<Violation> violations = validator.validate(cardWithTimes(timeoutSeconds, 60));

    if (valid) {
      assertThat(violations).isEmpty();
    } else {
      assertThat(violations).containsExactly(new Violation(Field.TIMEOUT_SECONDS, Reason.OUT_OF_RANGE));
    }
  }

  @ParameterizedTest
  @CsvSource({"30, true", "3600, true", "29, false", "3601, false"})
  void refreshRange(int refreshSeconds, boolean valid) {
    List<Violation> violations = validator.validate(cardWithTimes(10, refreshSeconds));

    if (valid) {
      assertThat(violations).isEmpty();
    } else {
      assertThat(violations).containsExactly(new Violation(Field.REFRESH_SECONDS, Reason.OUT_OF_RANGE));
    }
  }

  @Test
  void fieldPathsValid() {
    assertThat(validator.validate(cardWithPaths("incidents.open", " incidents.items[0].id ", "['a.b'].c", "incidents.items[-1].url"))).isEmpty();
    assertThat(validator.validate(cardWithPaths("", "", "", ""))).isEmpty();
  }

  @Test
  void fieldPathsMalformed() {
    assertThat(validator.validate(cardWithPaths("incidents.", "items[x]", "a b", "['a"))).containsExactly(
        new Violation(Field.VALUE_PATH, Reason.INVALID_PATH),
        new Violation(Field.DETAIL_PATH, Reason.INVALID_PATH),
        new Violation(Field.LINK_PATH, Reason.INVALID_PATH),
        new Violation(Field.RULE_PATH, 0, Reason.INVALID_PATH)
    );
    assertThat(validator.validate(cardWithPaths("ok", "ok", "..", "ok"))).containsExactly(
        new Violation(Field.RULE_PATH, 0, Reason.INVALID_PATH)
    );
  }

  @Test
  void rulePathMalformedIsReportedAtItsRow() {
    List<Rule> rules = List.of(
        new Rule("", RuleOperator.EXISTS, "", CardState.GREEN),
        new Rule("a b", RuleOperator.EXISTS, "", CardState.GREEN),
        new Rule("status", RuleOperator.EXISTS, "", CardState.GREEN)
    );

    assertThat(validator.validate(card("Title", "https://example.org", List.of(), 10, 60, rules, CardState.OFF, CardState.RED, "")))
        .containsExactly(new Violation(Field.RULE_PATH, 1, Reason.INVALID_PATH));
  }

  @Test
  void rulesTooMany() {
    Rule rule = new Rule("", RuleOperator.EXISTS, "", CardState.GREEN);

    assertThat(validator.validate(cardWithRules(Collections.nCopies(10, rule)))).isEmpty();
    assertThat(validator.validate(cardWithRules(Collections.nCopies(11, rule))))
        .containsExactly(new Violation(Field.RULES, Reason.TOO_MANY));
  }

  @Test
  void ruleOperatorAndStateRequired() {
    List<Rule> rules = List.of(
        new Rule("", null, "x", CardState.RED),
        new Rule("", RuleOperator.EQUALS, "x", null),
        new Rule("", null, "x", null)
    );

    assertThat(validator.validate(cardWithRules(rules))).containsExactly(
        new Violation(Field.RULE_OPERATOR, 0, Reason.REQUIRED),
        new Violation(Field.RULE_STATE, 1, Reason.REQUIRED),
        new Violation(Field.RULE_STATE, 2, Reason.REQUIRED),
        new Violation(Field.RULE_OPERATOR, 2, Reason.REQUIRED)
    );
  }

  @Test
  void ruleRegex() {
    List<Rule> rules = List.of(
        new Rule("", RuleOperator.MATCHES, "UP|OK", CardState.GREEN),
        new Rule("", RuleOperator.MATCHES, "", CardState.GREEN),
        new Rule("", RuleOperator.MATCHES, "(unclosed", CardState.GREEN)
    );

    assertThat(validator.validate(cardWithRules(rules))).containsExactly(
        new Violation(Field.RULE_OPERAND, 1, Reason.REQUIRED),
        new Violation(Field.RULE_OPERAND, 2, Reason.INVALID_REGEX)
    );
  }

  @Test
  void ruleNumericOperand() {
    List<Rule> rules = List.of(
        new Rule("", RuleOperator.LT, "5", CardState.GREEN),
        new Rule("", RuleOperator.LE, "-1.5e3", CardState.GREEN),
        new Rule("", RuleOperator.GT, " ", CardState.GREEN),
        new Rule("", RuleOperator.GE, "five", CardState.GREEN)
    );

    assertThat(validator.validate(cardWithRules(rules))).containsExactly(
        new Violation(Field.RULE_OPERAND, 2, Reason.REQUIRED),
        new Violation(Field.RULE_OPERAND, 3, Reason.NOT_A_NUMBER)
    );
  }

  @Test
  void states() {
    assertThat(validator.validate(cardWithStates(null, null))).containsExactly(
        new Violation(Field.DEFAULT_STATE, Reason.REQUIRED),
        new Violation(Field.ERROR_STATE, Reason.REQUIRED)
    );
    assertThat(validator.validate(cardWithStates(CardState.GREEN, CardState.GREEN))).containsExactly(
        new Violation(Field.ERROR_STATE, Reason.NOT_ALLOWED)
    );
    assertThat(validator.validate(cardWithStates(CardState.RED, CardState.OFF))).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"javascript:alert(1)", "intent://example.org", "example.org", "file:///sdcard/a"})
  void linkUrlMustBeWebUrl(String linkUrl) {
    assertThat(validator.validate(cardWithLinkUrl(linkUrl))).containsExactly(new Violation(Field.LINK_URL, Reason.NOT_WEB_URL));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "http://example.org", "https://example.org/dashboard?a=b"})
  void linkUrlValid(String linkUrl) {
    assertThat(validator.validate(cardWithLinkUrl(linkUrl))).isEmpty();
  }

  @Test
  void violationWithoutIndex() {
    assertThat(new Violation(Field.TITLE, Reason.REQUIRED).index()).isEqualTo(NO_INDEX);
  }

  private static CustomStateCard cardWithTitlePath(String titlePath) {
    CustomStateCard card = cardWithUrl("https://example.org");
    return new CustomStateCard(
        card.id(), card.title(), titlePath, "Service {value}", card.icon(), card.enabled(), card.onCallOnly(), card.url(),
        card.headers(), card.timeoutSeconds(), card.refreshSeconds(), card.valuePath(), card.valueFormat(),
        card.detailPath(), card.detailFormat(), card.rules(), card.defaultState(), card.errorState(), card.linkPath(),
        card.linkUrl()
    );
  }

  private static CustomStateCard cardWithTitle(String title) {
    return card(title, "https://example.org", List.of(), 10, 60, List.of(), CardState.OFF, CardState.RED, "");
  }

  private static CustomStateCard cardWithUrl(String url) {
    return card("Title", url, List.of(), 10, 60, List.of(), CardState.OFF, CardState.RED, "");
  }

  private static CustomStateCard cardWithHeaders(List<Header> headers) {
    return card("Title", "https://example.org", headers, 10, 60, List.of(), CardState.OFF, CardState.RED, "");
  }

  private static CustomStateCard cardWithTimes(int timeoutSeconds, int refreshSeconds) {
    return card("Title", "https://example.org", List.of(), timeoutSeconds, refreshSeconds, List.of(), CardState.OFF, CardState.RED, "");
  }

  private static CustomStateCard cardWithRules(List<Rule> rules) {
    return card("Title", "https://example.org", List.of(), 10, 60, rules, CardState.OFF, CardState.RED, "");
  }

  private static CustomStateCard cardWithStates(CardState defaultState, CardState errorState) {
    return card("Title", "https://example.org", List.of(), 10, 60, List.of(), defaultState, errorState, "");
  }

  private static CustomStateCard cardWithLinkUrl(String linkUrl) {
    return card("Title", "https://example.org", List.of(), 10, 60, List.of(), CardState.OFF, CardState.RED, linkUrl);
  }

  private static CustomStateCard cardWithPaths(String valuePath, String detailPath, String rulePath, String linkPath) {
    return new CustomStateCard(
        "id-1",
        "Title",
        "",
        "{value}",
        CardIcon.GENERIC,
        true,
        false,
        "https://example.org",
        List.of(),
        10,
        60,
        valuePath,
        "{value}",
        detailPath,
        "{value}",
        List.of(new Rule(rulePath, RuleOperator.EXISTS, "", CardState.GREEN)),
        CardState.OFF,
        CardState.RED,
        linkPath,
        ""
    );
  }

  private static CustomStateCard card(
      String title,
      String url,
      List<Header> headers,
      int timeoutSeconds,
      int refreshSeconds,
      List<Rule> rules,
      CardState defaultState,
      CardState errorState,
      String linkUrl
  ) {
    return new CustomStateCard(
        "id-1",
        title,
        "",
        "{value}",
        CardIcon.GENERIC,
        true,
        false,
        url,
        headers,
        timeoutSeconds,
        refreshSeconds,
        "value",
        "{value}",
        "",
        "{value}",
        rules,
        defaultState,
        errorState,
        "",
        linkUrl
    );
  }
}
