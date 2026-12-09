package com.github.frimtec.android.pikettassist.service.customstate;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult;
import com.github.frimtec.android.pikettassist.domain.CustomStateCardResult.Status;
import com.github.frimtec.android.pikettassist.domain.CustomStateCards;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.util.List;

class CardMapperTest {

  private static final Instant FETCHED_AT = Instant.parse("2026-12-07T10:15:30Z");
  private static final String LONG_TEXT = "x".repeat(100);

  private static final JsonElement RESPONSE = JsonParser.parseString("""
      {
        "status": "DEGRADED",
        "incidents": { "open": 3, "items": [ { "id": "INC-1", "url": "https://monitoring.example.org/inc/1" } ] },
        "healthy": true,
        "empty": "",
        "long": "%s",
        "nothing": null,
        "httpLink": " http://example.org/dashboard ",
        "unsafeLink": "javascript:alert(1)"
      }
      """.formatted(LONG_TEXT));

  private final CardMapper mapper = new CardMapper();

  @Test
  void exampleOfSpec() {
    CustomStateCard card = CustomStateCards.parse("""
        {
          "version": 1,
          "cards": [
            {
              "id": "5b0c0c0e-5f0a-4a43-9c53-0d7c6f1f2a11",
              "title": "Monitoring",
              "icon": "SERVER",
              "enabled": true,
              "onCallOnly": false,
              "url": "https://monitoring.example.org/api/v1/summary",
              "headers": [ { "name": "Authorization", "value": "Bearer <token>" } ],
              "timeoutSeconds": 10,
              "refreshSeconds": 60,
              "valuePath": "incidents.open",
              "valueFormat": "{value} open incidents",
              "detailPath": "incidents.items[0].id",
              "detailFormat": "first: {value}",
              "rules": [
                { "path": "status", "operator": "EQUALS", "operand": "UP", "state": "GREEN" },
                { "path": "status", "operator": "EQUALS", "operand": "DEGRADED", "state": "YELLOW" },
                { "path": "status", "operator": "MATCHES", "operand": "DOWN|OUTAGE", "state": "RED" }
              ],
              "defaultState": "OFF",
              "errorState": "RED",
              "linkPath": "incidents.items[0].url"
            }
          ]
        }
        """).get(0);

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result).isEqualTo(new CustomStateCardResult(
        Status.OK,
        200,
        null,
        "3 open incidents",
        "first: INC-1",
        CardState.YELLOW,
        "https://monitoring.example.org/inc/1",
        FETCHED_AT
    ));
    assertThat(result.isOk()).isTrue();
  }

  @Test
  void withoutAnyPathOnlyTheDefaultStateIsShown() {
    CustomStateCardResult result = mapper.map(card("'defaultState': 'GREEN'"), RESPONSE, 204, FETCHED_AT);

    assertThat(result).isEqualTo(new CustomStateCardResult(Status.OK, 204, null, "", null, CardState.GREEN, null, FETCHED_AT));
  }

  @Test
  void withoutValuePathOnlyTheTrafficLightIsShown() {
    CustomStateCard card = card("'rules': [ { 'path': 'status', 'operator': 'EQUALS', 'operand': 'degraded', 'state': 'YELLOW' } ]");

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEmpty();
    assertThat(result.detailText()).isNull();
    assertThat(result.state()).isEqualTo(CardState.YELLOW);
  }

  @Test
  void withoutValuePathAMissingStateValueIsNoError() {
    CustomStateCard card = card("'rules': [ { 'path': 'missing', 'operator': 'NOT_EXISTS', 'state': 'YELLOW' } ]");

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEmpty();
    assertThat(result.state()).isEqualTo(CardState.YELLOW);
  }

  @Test
  void rulePathDefaultsToValuePathAndRulesSeeTheUnformattedValue() {
    CustomStateCard card = card("""
        'valuePath': 'incidents.open', 'valueFormat': '{value} open',
        'rules': [ { 'operator': 'GE', 'operand': '10', 'state': 'RED' }, { 'operator': 'GT', 'operand': '2', 'state': 'YELLOW' } ]
        """);

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEqualTo("3 open");
    assertThat(result.state()).isEqualTo(CardState.YELLOW);
  }

  @Test
  void sentencePlaceholderFormatsAllTextsAndRulesSeeTheUnformattedValue() {
    CustomStateCard card = card("""
        'titlePath': 'status', 'titleFormat': 'Service {value:sentence}',
        'valuePath': 'status', 'valueFormat': '{value:sentence}',
        'detailPath': 'status', 'detailFormat': '{value:sentence} ({value})',
        'rules': [ { 'operator': 'MATCHES', 'operand': 'DEGRADED', 'state': 'YELLOW' } ]
        """);

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.titleText()).isEqualTo("Service Degraded");
    assertThat(result.valueText()).isEqualTo("Degraded");
    assertThat(result.detailText()).isEqualTo("Degraded (DEGRADED)");
    assertThat(result.state()).isEqualTo(CardState.YELLOW);
  }

  @ParameterizedTest
  @CsvSource({
      "healthy, true",
      "empty, ''",
      "incidents.items.length, 1",
      "incidents.items[-1].id, INC-1"
  })
  void scalarValues(String valuePath, String expectedValueText) {
    CustomStateCardResult result = mapper.map(card("'valuePath': '%s'".formatted(valuePath)), RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEqualTo(expectedValueText);
    assertThat(result.state()).isEqualTo(CardState.OFF);
  }

  @Test
  void valueTextIsCutTo60Characters() {
    CustomStateCardResult result = mapper.map(card("'valuePath': 'long', 'valueFormat': 'v: {value}'"), RESPONSE, 200, FETCHED_AT);

    assertThat(result.valueText()).isEqualTo("v: " + "x".repeat(56) + "…").hasSize(60);
  }

  @ParameterizedTest
  @CsvSource({"missing", "nothing", "status.missing", "incidents.items[1].id", "incidents["})
  void missingValueWithStateValueIsNoError(String valuePath) {
    CustomStateCard card = card("""
        'valuePath': '%s',
        'rules': [ { 'path': 'status', 'operator': 'EQUALS', 'operand': 'DEGRADED', 'state': 'YELLOW' } ]
        """.formatted(valuePath));

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isNull();
    assertThat(result.state()).isEqualTo(CardState.YELLOW);
  }

  @Test
  void valueWithMissingStateValueIsNoError() {
    CustomStateCard card = card("""
        'valuePath': 'incidents.open',
        'rules': [ { 'path': 'missing', 'operator': 'EXISTS', 'state': 'GREEN' }, { 'path': 'missing', 'operator': 'NOT_EXISTS', 'state': 'YELLOW' } ]
        """);

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEqualTo("3");
    assertThat(result.state()).isEqualTo(CardState.YELLOW);
  }

  @ParameterizedTest
  @CsvSource({
      // value path, rule path
      "missing, ''",
      "nothing, ''",
      "missing, nothing",
      "missing, status.missing",
      "incidents[, ''",
      // object or array selected
      "incidents, ''",
      "incidents.items, ''",
      "incidents, status",
      "status, incidents",
      "status, incidents.items",
      "'', incidents"
  })
  void mappingError(String valuePath, String rulePath) {
    CustomStateCard card = card("""
        'valuePath': '%s', 'detailPath': 'incidents.items[0].id', 'linkUrl': 'https://example.org',
        'rules': [ { 'path': '%s', 'operator': 'NOT_EXISTS', 'state': 'GREEN' } ], 'defaultState': 'GREEN', 'errorState': 'YELLOW'
        """.formatted(valuePath, rulePath));

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result).isEqualTo(new CustomStateCardResult(Status.NO_VALUE, 200, null, "", null, CardState.YELLOW, null, FETCHED_AT));
    assertThat(result.isOk()).isFalse();
  }

  @Test
  void titleFromPathWithFormat() {
    CustomStateCard card = card("'titlePath': 'incidents.items[0].id', 'titleFormat': 'Incident {value}', 'valuePath': 'status'");

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.titleText()).isEqualTo("Incident INC-1");
    assertThat(result.valueText()).isEqualTo("DEGRADED");
  }

  @Test
  void titleIsCutTo40Characters() {
    CustomStateCardResult result = mapper.map(card("'titlePath': 'long', 'titleFormat': 't: {value}'"), RESPONSE, 200, FETCHED_AT);

    assertThat(result.titleText()).isEqualTo("t: " + "x".repeat(36) + "…").hasSize(40);
  }

  @ParameterizedTest
  @CsvSource({"''", "missing", "nothing", "empty", "incidents", "incidents["})
  void titleWithoutUsableValueIsNoError(String titlePath) {
    CustomStateCard card = card("'titlePath': '%s', 'titleFormat': '{value}', 'valuePath': 'status'".formatted(titlePath));

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.titleText()).isNull();
    assertThat(result.valueText()).isEqualTo("DEGRADED");
  }

  @Test
  void mappingErrorHasNoTitle() {
    CustomStateCard card = card("'titlePath': 'status', 'valuePath': 'incidents'");

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.NO_VALUE);
    assertThat(result.titleText()).isNull();
  }

  @Test
  void listOfArrayElements() {
    JsonElement response = JsonParser.parseString("""
        { "services": [ { "name": "api", "up": false }, { "name": "db", "up": true }, { "name": "mq", "up": false } ] }
        """);
    CustomStateCard card = card("""
        'valuePath': 'services[*].name', 'valueFormat': 'Services: {value}',
        'rules': [ { 'path': 'services[*].up', 'operator': 'MATCHES', 'operand': '.*false.*', 'state': 'RED' } ],
        'defaultState': 'GREEN'
        """);

    CustomStateCardResult result = mapper.map(card, response, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEqualTo("Services: api, db, mq");
    assertThat(result.state()).isEqualTo(CardState.RED);
  }

  @Test
  void eachRuleIsEvaluatedOnItsOwnPath() {
    CustomStateCard card = card("""
        'valuePath': 'incidents.open',
        'rules': [
          { 'path': 'healthy', 'operator': 'EQUALS', 'operand': 'false', 'state': 'RED' },
          { 'operator': 'GE', 'operand': '5', 'state': 'RED' },
          { 'path': 'status', 'operator': 'EQUALS', 'operand': 'DEGRADED', 'state': 'YELLOW' },
          { 'operator': 'GE', 'operand': '1', 'state': 'GREEN' }
        ]
        """);

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEqualTo("3");
    assertThat(result.state()).isEqualTo(CardState.YELLOW);
  }

  @Test
  void missingValueIsNoErrorIfAnyRulePathSelectsAValue() {
    CustomStateCard card = card("""
        'valuePath': 'missing',
        'rules': [
          { 'path': 'nothing', 'operator': 'EXISTS', 'state': 'RED' },
          { 'path': 'status', 'operator': 'EQUALS', 'operand': 'UP', 'state': 'GREEN' }
        ],
        'defaultState': 'YELLOW'
        """);

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isNull();
    assertThat(result.state()).isEqualTo(CardState.YELLOW);
  }

  @Test
  void structureSelectedByALaterRuleIsAMappingError() {
    CustomStateCard card = card("""
        'valuePath': 'incidents.open',
        'rules': [
          { 'operator': 'EXISTS', 'state': 'GREEN' },
          { 'path': 'incidents.items', 'operator': 'EXISTS', 'state': 'RED' }
        ]
        """);

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.NO_VALUE);
    assertThat(result.state()).isEqualTo(CardState.RED);
  }

  @ParameterizedTest
  @CsvSource(nullValues = "NONE", value = {
      // detail path, detail format, second line
      "incidents.items[0].id, 'first: {value}', first: INC-1",
      "incidents.items[0].id, '', INC-1",
      "incidents.open, '{value} open', 3 open",
      "healthy, 'healthy: {value}', healthy: true",
      "empty, 'static', static",
      "empty, '{value}', NONE",
      "missing, 'first: {value}', NONE",
      "nothing, 'first: {value}', NONE",
      "incidents, 'first: {value}', NONE",
      "incidents.items, 'first: {value}', NONE",
      "incidents[, 'first: {value}', NONE",
      "'', 'first: {value}', NONE"
  })
  void secondLine(String detailPath, String detailFormat, String expectedDetailText) {
    CustomStateCard card = card("""
        'valuePath': 'incidents.open', 'detailPath': '%s', 'detailFormat': '%s',
        'rules': [ { 'operator': 'EQUALS', 'operand': '3', 'state': 'YELLOW' } ]
        """.formatted(detailPath, detailFormat));

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    // the second line never causes a mapping error and never influences the traffic light
    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEqualTo("3");
    assertThat(result.state()).isEqualTo(CardState.YELLOW);
    assertThat(result.detailText()).isEqualTo(expectedDetailText);
  }

  @Test
  void secondLineAloneWithoutValuePath() {
    CustomStateCard card = card("'detailPath': 'incidents.items[0].id', 'detailFormat': 'first: {value}'");

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.valueText()).isEmpty();
    assertThat(result.detailText()).isEqualTo("first: INC-1");
  }

  @Test
  void secondLineIsCutTo60Characters() {
    CustomStateCardResult result = mapper.map(card("'valuePath': 'status', 'detailPath': 'long'"), RESPONSE, 200, FETCHED_AT);

    assertThat(result.detailText()).isEqualTo("x".repeat(59) + "…");
  }

  @ParameterizedTest
  @CsvSource(nullValues = "NONE", value = {
      // link path, link URL, link
      "incidents.items[0].url, https://static.example.org, https://monitoring.example.org/inc/1",
      "incidents.items[0].url, '', https://monitoring.example.org/inc/1",
      "httpLink, https://static.example.org, http://example.org/dashboard",
      "'', https://static.example.org, https://static.example.org",
      "'', ' http://static.example.org/a?b=c ', http://static.example.org/a?b=c",
      // link path does not resolve to a web URL
      "missing, https://static.example.org, https://static.example.org",
      "nothing, https://static.example.org, https://static.example.org",
      "status, https://static.example.org, https://static.example.org",
      "incidents, https://static.example.org, https://static.example.org",
      "incidents[, https://static.example.org, https://static.example.org",
      "unsafeLink, https://static.example.org, https://static.example.org",
      "unsafeLink, '', NONE",
      "missing, '', NONE",
      "'', '', NONE",
      "'', javascript:alert(1), NONE",
      "'', intent://example.org, NONE",
      "'', example.org, NONE"
  })
  void link(String linkPath, String linkUrl, String expectedLink) {
    CustomStateCard card = card("'valuePath': 'status', 'linkPath': '%s', 'linkUrl': '%s'".formatted(linkPath, linkUrl));

    CustomStateCardResult result = mapper.map(card, RESPONSE, 200, FETCHED_AT);

    assertThat(result.status()).isEqualTo(Status.OK);
    assertThat(result.link()).isEqualTo(expectedLink);
  }

  @Test
  void missingStatesFallBackToTheirDefaults() {
    assertThat(mapper.map(cardWithoutStates("status"), RESPONSE, 200, FETCHED_AT).state()).isEqualTo(CardState.OFF);
    assertThat(mapper.map(cardWithoutStates("missing"), RESPONSE, 200, FETCHED_AT).state()).isEqualTo(CardState.RED);
  }

  /**
   * @param members members of the card definition, with single quotes for readability
   */
  private static CustomStateCard card(String members) {
    List<CustomStateCard> cards = CustomStateCards.parse(
        "{ 'version': 1, 'cards': [ { 'id': 'id-1', 'title': 'Title', 'url': 'https://example.org', " + members + " } ] }"
    );
    assertThat(cards).hasSize(1);
    return cards.get(0);
  }

  private static CustomStateCard cardWithoutStates(String valuePath) {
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
        "",
        "{value}",
        List.of(),
        null,
        null,
        "",
        ""
    );
  }
}
