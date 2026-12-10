package com.github.frimtec.android.pikettassist.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

class CustomStateCardsTest {

  private static final String SPEC_EXAMPLE = """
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
            "headers": [ { "name": "Authorization", "value": "Bearer token" } ],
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
      """;

  @Test
  void parseSpecExample() {
    List<CustomStateCard> cards = CustomStateCards.parse(SPEC_EXAMPLE);

    assertThat(cards).containsExactly(new CustomStateCard(
        "5b0c0c0e-5f0a-4a43-9c53-0d7c6f1f2a11",
        "Monitoring",
        "",
        "{value}",
        CardIcon.SERVER,
        true,
        false,
        "https://monitoring.example.org/api/v1/summary",
        List.of(new Header("Authorization", "Bearer token")),
        10,
        60,
        "incidents.open",
        "{value} open incidents",
        "incidents.items[0].id",
        "first: {value}",
        List.of(
            new Rule("status", RuleOperator.EQUALS, "UP", CardState.GREEN),
            new Rule("status", RuleOperator.EQUALS, "DEGRADED", CardState.YELLOW),
            new Rule("status", RuleOperator.MATCHES, "DOWN|OUTAGE", CardState.RED)
        ),
        CardState.OFF,
        CardState.RED,
        "incidents.items[0].url",
        ""
    ));
  }

  @Test
  void roundTrip() {
    List<CustomStateCard> cards = CustomStateCards.parse(SPEC_EXAMPLE);

    String json = CustomStateCards.toJson(cards);

    assertThat(json).contains("\"version\": 1");
    assertThat(CustomStateCards.parse(json)).isEqualTo(cards);
  }

  @Test
  void roundTripEmpty() {
    assertThat(CustomStateCards.parse(CustomStateCards.toJson(List.of()))).isEmpty();
  }

  @Test
  void parseMinimalCardAppliesDefaults() {
    List<CustomStateCard> cards = CustomStateCards.parse(document(card("id-1", "Title", "")));

    assertThat(cards).hasSize(1);
    CustomStateCard card = cards.get(0);
    assertThat(card.titlePath()).isEmpty();
    assertThat(card.titleFormat()).isEqualTo("{value}");
    assertThat(card.icon()).isEqualTo(CardIcon.GENERIC);
    assertThat(card.enabled()).isTrue();
    assertThat(card.onCallOnly()).isFalse();
    assertThat(card.headers()).isEmpty();
    assertThat(card.timeoutSeconds()).isEqualTo(10);
    assertThat(card.refreshSeconds()).isEqualTo(60);
    assertThat(card.valuePath()).isEmpty();
    assertThat(card.valueFormat()).isEqualTo("{value}");
    assertThat(card.detailPath()).isEmpty();
    assertThat(card.detailFormat()).isEqualTo("{value}");
    assertThat(card.rules()).isEmpty();
    assertThat(card.defaultState()).isEqualTo(CardState.OFF);
    assertThat(card.errorState()).isEqualTo(CardState.RED);
    assertThat(card.linkPath()).isEmpty();
    assertThat(card.linkUrl()).isEmpty();
  }

  @Test
  void parseIgnoresUnknownMembers() {
    String json = "{\"version\": 2, \"future\": {\"a\": 1}, \"cards\": [" + card("id-1", "Title", ", \"future\": [1, 2]") + "]}";

    assertThat(CustomStateCards.parse(json)).extracting(CustomStateCard::id).containsExactly("id-1");
  }

  @Test
  void parseUnknownEnumValuesFallBack() {
    String members = """
        , "icon": "ROCKET", "defaultState": "BLUE", "errorState": "BLUE",
        "rules": [ { "operator": "CONTAINS", "operand": "x", "state": "PURPLE" } ]
        """;

    CustomStateCard card = CustomStateCards.parse(document(card("id-1", "Title", members))).get(0);

    assertThat(card.icon()).isEqualTo(CardIcon.GENERIC);
    assertThat(card.defaultState()).isEqualTo(CardState.OFF);
    assertThat(card.errorState()).isEqualTo(CardState.RED);
    assertThat(card.rules()).containsExactly(new Rule("", null, "x", null));
  }

  @Test
  void parseGreenErrorStateFallsBack() {
    CustomStateCard card = CustomStateCards.parse(document(card("id-1", "Title", ", \"errorState\": \"GREEN\""))).get(0);

    assertThat(card.errorState()).isEqualTo(CardState.RED);
  }

  @Test
  void parseMistypedMembersGetDefaults() {
    String members = """
        , "enabled": "yes", "timeoutSeconds": "fast", "refreshSeconds": [1],
        "headers": "none", "rules": {"a": 1}, "valuePath": {"a": 1}
        """;

    CustomStateCard card = CustomStateCards.parse(document(card("id-1", "Title", members))).get(0);

    assertThat(card.enabled()).isTrue();
    assertThat(card.timeoutSeconds()).isEqualTo(10);
    assertThat(card.refreshSeconds()).isEqualTo(60);
    assertThat(card.headers()).isEmpty();
    assertThat(card.rules()).isEmpty();
    assertThat(card.valuePath()).isEmpty();
  }

  @Test
  void parseClampsNumericRanges() {
    CustomStateCard low = CustomStateCards.parse(document(card("id-1", "Title", ", \"timeoutSeconds\": 0, \"refreshSeconds\": 1"))).get(0);
    CustomStateCard high = CustomStateCards.parse(document(card("id-1", "Title", ", \"timeoutSeconds\": 31, \"refreshSeconds\": 1e12"))).get(0);

    assertThat(low.timeoutSeconds()).isEqualTo(1);
    assertThat(low.refreshSeconds()).isEqualTo(30);
    assertThat(high.timeoutSeconds()).isEqualTo(30);
    assertThat(high.refreshSeconds()).isEqualTo(3600);
  }

  @Test
  void parseCutsTitleAndTrims() {
    String longTitle = "x".repeat(50);

    CustomStateCard card = CustomStateCards.parse(document(card(" id-1 ", " " + longTitle + " ", ""))).get(0);

    assertThat(card.id()).isEqualTo("id-1");
    assertThat(card.title()).isEqualTo("x".repeat(40));
  }

  @Test
  void parseDropsCardsWithoutIdTitleOrUrl() {
    String json = document(
        "{\"title\": \"No id\", \"url\": \"https://example.org\"}",
        "{\"id\": \"id-2\", \"url\": \"https://example.org\"}",
        "{\"id\": \"id-3\", \"title\": \"No url\"}",
        "\"not an object\"",
        card("id-4", "Valid", "")
    );

    assertThat(CustomStateCards.parse(json)).extracting(CustomStateCard::id).containsExactly("id-4");
  }

  @Test
  void parseDropsDuplicateIds() {
    String json = document(card("id-1", "First", ""), card("id-1", "Second", ""));

    assertThat(CustomStateCards.parse(json)).extracting(CustomStateCard::title).containsExactly("First");
  }

  @Test
  void parseEnforcesLimits() {
    String headers = IntStream.range(0, 12)
        .mapToObj(i -> "{\"name\": \"H" + i + "\", \"value\": \"v\"}")
        .collect(Collectors.joining(","));
    String rules = IntStream.range(0, 12)
        .mapToObj(i -> "{\"operator\": \"EQUALS\", \"operand\": \"" + i + "\", \"state\": \"RED\"}")
        .collect(Collectors.joining(","));
    String[] cards = IntStream.range(0, 12)
        .mapToObj(i -> card("id-" + i, "Title", ", \"headers\": [" + headers + "], \"rules\": [" + rules + "]"))
        .toArray(String[]::new);

    List<CustomStateCard> parsed = CustomStateCards.parse(document(cards));

    assertThat(parsed).hasSize(CustomStateCards.MAX_CARDS);
    assertThat(parsed.get(0).headers()).hasSize(10);
    assertThat(parsed.get(0).rules()).hasSize(10);
  }

  @Test
  void parseDropsHeadersWithoutName() {
    String members = ", \"headers\": [ {\"value\": \"v\"}, {\"name\": \" \", \"value\": \"v\"}, {\"name\": \"X-Key\"} ]";

    CustomStateCard card = CustomStateCards.parse(document(card("id-1", "Title", members))).get(0);

    assertThat(card.headers()).containsExactly(new Header("X-Key", ""));
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "{", "not json", "[]", "42", "null", "{}", "{\"cards\": {}}", "{\"cards\": \"x\"}"})
  void parseUnreadableDocumentYieldsNoCards(String json) {
    assertThat(CustomStateCards.parse(json)).isEmpty();
  }

  @Test
  void parseTitlePathAndFormat() {
    CustomStateCard card = CustomStateCards.parse(document(card("id-1", "Title", """
        , "titlePath": " service.name ", "titleFormat": "Service {value}"
        """))).get(0);

    assertThat(card.titlePath()).isEqualTo("service.name");
    assertThat(card.titleFormat()).isEqualTo("Service {value}");
    assertThat(CustomStateCards.parse(CustomStateCards.toJson(List.of(card)))).containsExactly(card);
  }

  @Test
  void effectivePath() {
    CustomStateCard card = CustomStateCards.parse(document(card("id-1", "Title", """
        , "valuePath": "a.b", "rules": [ { "operator": "EXISTS", "state": "GREEN" }, { "path": " c ", "operator": "EXISTS", "state": "RED" } ]
        """))).get(0);

    assertThat(card.rules()).extracting(Rule::path).containsExactly("", "c");
    assertThat(card.effectivePath(card.rules().get(0))).isEqualTo("a.b");
    assertThat(card.effectivePath(card.rules().get(1))).isEqualTo("c");
  }

  @Test
  void containsHeaders() {
    String header = ", \"headers\": [ {\"name\": \"Authorization\", \"value\": \"Bearer token\"} ]";
    List<CustomStateCard> without = CustomStateCards.parse(document(card("id-1", "First", ""), card("id-2", "Second", "")));
    List<CustomStateCard> with = CustomStateCards.parse(document(card("id-1", "First", ""), card("id-2", "Second", header)));
    List<CustomStateCard> withDisabled = CustomStateCards.parse(document(card("id-1", "First", ", \"enabled\": false" + header)));

    assertThat(CustomStateCards.containsHeaders(List.of())).isFalse();
    assertThat(CustomStateCards.containsHeaders(without)).isFalse();
    assertThat(CustomStateCards.containsHeaders(with)).isTrue();
    assertThat(CustomStateCards.containsHeaders(withDisabled)).isTrue();
  }

  @Test
  void parseTemplateCardSetsIdEnabledAndClearsHeaderValues() {
    JsonObject template = JsonParser.parseString("""
        {
          "id": "template-id",
          "enabled": false,
          "title": "GitHub", "icon": "CLOUD",
          "url": "https://www.githubstatus.com/api/v2/status.json",
          "headers": [ { "name": "Authorization", "value": "Bearer secret" }, { "name": "X-Team" } ],
          "valuePath": "status.description",
          "rules": [
            { "path": "status.indicator", "operator": "EQUALS", "operand": "none", "state": "GREEN" },
            { "path": "status.indicator", "operator": "MATCHES", "operand": "major|critical", "state": "RED" }
          ],
          "defaultState": "OFF", "errorState": "RED"
        }
        """).getAsJsonObject();

    CustomStateCard card = CustomStateCards.parseTemplateCard(template, "new-id").orElseThrow();

    assertThat(card.id()).isEqualTo("new-id");
    assertThat(card.enabled()).isTrue();
    assertThat(card.title()).isEqualTo("GitHub");
    assertThat(card.icon()).isEqualTo(CardIcon.CLOUD);
    assertThat(card.headers()).containsExactly(new Header("Authorization", ""), new Header("X-Team", ""));
    assertThat(card.rules()).containsExactly(
        new Rule("status.indicator", RuleOperator.EQUALS, "none", CardState.GREEN),
        new Rule("status.indicator", RuleOperator.MATCHES, "major|critical", CardState.RED)
    );
    assertThat(card.valueFormat()).isEqualTo("{value}");
    assertThat(card.timeoutSeconds()).isEqualTo(10);
    assertThat(card.refreshSeconds()).isEqualTo(60);
  }

  @Test
  void parseTemplateCardPassesValidator() {
    JsonObject template = JsonParser.parseString("""
        {
          "title": "GitHub", "icon": "CLOUD",
          "url": "https://www.githubstatus.com/api/v2/status.json",
          "valuePath": "status.description",
          "rules": [ { "path": "status.indicator", "operator": "EQUALS", "operand": "none", "state": "GREEN" } ],
          "defaultState": "OFF", "errorState": "RED"
        }
        """).getAsJsonObject();

    CustomStateCard card = CustomStateCards.parseTemplateCard(template, "new-id").orElseThrow();

    assertThat(new CustomStateCardValidator().validate(card)).isEmpty();
  }

  @Test
  void parseTemplateCardAppliesLimits() {
    String rules = IntStream.range(0, 12)
        .mapToObj(i -> "{ \"path\": \"a\", \"operator\": \"EXISTS\", \"state\": \"GREEN\" }")
        .collect(Collectors.joining(","));
    JsonObject template = JsonParser.parseString("{ \"title\": \"" + "x".repeat(50) + "\", \"url\": \"https://example.org\", "
        + "\"timeoutSeconds\": 99, \"refreshSeconds\": 1, \"errorState\": \"GREEN\", \"rules\": [" + rules + "] }").getAsJsonObject();

    CustomStateCard card = CustomStateCards.parseTemplateCard(template, "new-id").orElseThrow();

    assertThat(card.title()).hasSize(CustomStateCard.TITLE_MAX_LENGTH);
    assertThat(card.timeoutSeconds()).isEqualTo(CustomStateCard.TIMEOUT_SECONDS_MAX);
    assertThat(card.refreshSeconds()).isEqualTo(CustomStateCard.REFRESH_SECONDS_MIN);
    assertThat(card.errorState()).isEqualTo(CardState.RED);
    assertThat(card.rules()).hasSize(CustomStateCard.MAX_RULES);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{ \"url\": \"https://example.org\" }",
      "{ \"title\": \"T\" }",
      "{ \"title\": \" \", \"url\": \"https://example.org\" }",
      "{ \"title\": [], \"url\": \"https://example.org\" }"
  })
  void parseTemplateCardWithoutTitleOrUrlIsEmpty(String json) {
    assertThat(CustomStateCards.parseTemplateCard(JsonParser.parseString(json).getAsJsonObject(), "new-id")).isEmpty();
  }

  @ParameterizedTest
  @NullAndEmptySource
  void parseTemplateCardWithoutIdIsEmpty(String id) {
    JsonObject template = JsonParser.parseString("{ \"title\": \"T\", \"url\": \"https://example.org\" }").getAsJsonObject();

    assertThat(CustomStateCards.parseTemplateCard(template, id)).isEmpty();
  }

  @Test
  void recordNormalizesNulls() {
    CustomStateCard card = new CustomStateCard(null, null, null, null, null, true, false, null, null, 10, 60, null, null, null, null, null, null, null, null, null);

    assertThat(card.id()).isEmpty();
    assertThat(card.headers()).isEmpty();
    assertThat(card.rules()).isEmpty();
    assertThat(card.linkUrl()).isEmpty();
    assertThat(new Header(null, null)).isEqualTo(new Header("", ""));
    assertThat(new Rule(null, RuleOperator.EXISTS, null, CardState.GREEN)).isEqualTo(new Rule("", RuleOperator.EXISTS, "", CardState.GREEN));
  }

  private static String document(String... cards) {
    return "{\"version\": 1, \"cards\": [" + String.join(",", cards) + "]}";
  }

  private static String card(String id, String title, String furtherMembers) {
    return "{\"id\": \"" + id + "\", \"title\": \"" + title + "\", \"url\": \"https://example.org/api\"" + furtherMembers + "}";
  }
}
