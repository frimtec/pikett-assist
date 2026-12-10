package com.github.frimtec.android.pikettassist.ui.settings;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;
import com.github.frimtec.android.pikettassist.domain.CustomStateCards;
import com.github.frimtec.android.pikettassist.domain.RuleOperator;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Field;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Reason;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Violation;
import com.github.frimtec.android.pikettassist.util.GsonHelper;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

class CustomStateCardFormTest {

  private static final CustomStateCard FULL_CARD = new CustomStateCard(
      "id-1",
      "Monitoring",
      "service.name",
      "Monitoring {value}",
      CardIcon.SERVER,
      false,
      true,
      "https://monitoring.example.org/api/v1/summary",
      List.of(new Header("Authorization", "Bearer token")),
      15,
      120,
      "incidents.open",
      "{value} open incidents",
      "incidents.items[0].id",
      "first: {value}",
      List.of(
          new Rule("status", RuleOperator.EQUALS, "UP", CardState.GREEN),
          new Rule("", RuleOperator.MATCHES, "DOWN|OUTAGE", CardState.RED)
      ),
      CardState.GREEN,
      CardState.YELLOW,
      "incidents.items[0].url",
      "https://monitoring.example.org"
  );

  @Test
  void cardToFormAndBack() {
    CustomStateCardForm form = CustomStateCardForm.of(FULL_CARD);

    assertThat(form.timeoutSeconds()).isEqualTo("15");
    assertThat(form.refreshSeconds()).isEqualTo("120");
    assertThat(form.toCard()).isEqualTo(FULL_CARD);
  }

  @Test
  void templateFormDiffersFromNewCardForm() {
    CustomStateCard template = CustomStateCards.parseTemplateCard(JsonParser.parseString("""
        {
          "title": "GitHub", "icon": "CLOUD",
          "url": "https://www.githubstatus.com/api/v2/status.json",
          "headers": [ { "name": "Authorization", "value": "" } ],
          "valuePath": "status.description",
          "rules": [ { "path": "status.indicator", "operator": "EQUALS", "operand": "none", "state": "GREEN" } ]
        }
        """).getAsJsonObject(), "template-id").orElseThrow();

    CustomStateCardForm form = CustomStateCardForm.ofTemplate(template, "id-new");

    // the editor compares with the new card form, so leaving an unsaved template asks to discard it
    assertThat(form).isNotEqualTo(CustomStateCardForm.newCard("id-new"));
    assertThat(form.id()).isEqualTo("id-new");
    assertThat(form.toCard()).isEqualTo(new CustomStateCard(
        "id-new",
        template.title(),
        template.titlePath(),
        template.titleFormat(),
        template.icon(),
        true,
        template.onCallOnly(),
        template.url(),
        template.headers(),
        template.timeoutSeconds(),
        template.refreshSeconds(),
        template.valuePath(),
        template.valueFormat(),
        template.detailPath(),
        template.detailFormat(),
        template.rules(),
        template.defaultState(),
        template.errorState(),
        template.linkPath(),
        template.linkUrl()
    ));
    assertThat(new CustomStateCardValidator().validate(form.toCard())).isEmpty();
  }

  @Test
  void newCardHasTheDefaults() {
    CustomStateCard card = CustomStateCardForm.newCard("id-new").toCard();

    assertThat(card).isEqualTo(new CustomStateCard(
        "id-new",
        "",
        "",
        "{value}",
        CardIcon.GENERIC,
        true,
        false,
        "",
        List.of(),
        10,
        60,
        "",
        "{value}",
        "",
        "{value}",
        List.of(),
        CardState.OFF,
        CardState.RED,
        "",
        ""
    ));
  }

  @Test
  void newCardWithTitleAndUrlIsValid() {
    CustomStateCardForm form = form(CustomStateCardForm.newCard("id-new"), "Title", "https://example.org", "10", "60");

    assertThat(new CustomStateCardValidator().validate(form.toCard())).isEmpty();
  }

  @Test
  void unknownEnumValuesOfAnImportedCardGetTheDefaults() {
    CustomStateCard card = new CustomStateCard("id-1", "Title", "", "{value}", null, true, false, "https://example.org", null, 10, 60,
        "", "", "", "", null, null, null, "", "");

    CustomStateCardForm form = CustomStateCardForm.of(card);

    assertThat(form.icon()).isEqualTo(CardIcon.GENERIC);
    assertThat(form.defaultState()).isEqualTo(CardState.OFF);
    assertThat(form.errorState()).isEqualTo(CardState.RED);
  }

  @Test
  void toCardTrimsTextsAndAppliesTheFormatDefault() {
    CustomStateCardForm form = new CustomStateCardForm(
        "id-1",
        "  Title ",
        " service.name ",
        "",
        null,
        true,
        false,
        " https://example.org/api ",
        List.of(new Header(" X-Api-Key ", " secret "), new Header("", ""), new Header("  ", ""), new Header("", "value only")),
        " 5 ",
        " 300 ",
        " a.b ",
        "",
        " c ",
        "",
        List.of(new Rule(" d ", RuleOperator.EQUALS, " UP ", CardState.GREEN)),
        null,
        null,
        " e ",
        " https://example.org/link "
    );

    CustomStateCard card = form.toCard();

    assertThat(card.title()).isEqualTo("Title");
    assertThat(card.titlePath()).isEqualTo("service.name");
    assertThat(card.titleFormat()).isEqualTo("{value}");
    assertThat(card.icon()).isEqualTo(CardIcon.GENERIC);
    assertThat(card.url()).isEqualTo("https://example.org/api");
    // the header value is kept as typed, rows without any input are dropped
    assertThat(card.headers()).containsExactly(new Header("X-Api-Key", " secret "), new Header("", "value only"));
    assertThat(card.timeoutSeconds()).isEqualTo(5);
    assertThat(card.refreshSeconds()).isEqualTo(300);
    assertThat(card.valuePath()).isEqualTo("a.b");
    assertThat(card.valueFormat()).isEqualTo("{value}");
    assertThat(card.detailPath()).isEqualTo("c");
    assertThat(card.detailFormat()).isEqualTo("{value}");
    // the rule path is trimmed, the operand is kept as typed
    assertThat(card.rules()).containsExactly(new Rule("d", RuleOperator.EQUALS, " UP ", CardState.GREEN));
    assertThat(card.defaultState()).isEqualTo(CardState.OFF);
    assertThat(card.errorState()).isEqualTo(CardState.RED);
    assertThat(card.linkPath()).isEqualTo("e");
    assertThat(card.linkUrl()).isEqualTo("https://example.org/link");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "abc", "1.5", "99999999999"})
  void numericFieldThatIsNotANumberIsRejectedByTheValidator(String text) {
    CustomStateCardForm form = form(CustomStateCardForm.newCard("id-1"), "Title", "https://example.org", text, text);

    CustomStateCard card = form.toCard();

    assertThat(card.timeoutSeconds()).isEqualTo(CustomStateCardForm.NOT_A_NUMBER);
    assertThat(card.refreshSeconds()).isEqualTo(CustomStateCardForm.NOT_A_NUMBER);
    assertThat(new CustomStateCardValidator().validate(card)).containsExactly(
        new Violation(Field.TIMEOUT_SECONDS, Reason.OUT_OF_RANGE),
        new Violation(Field.REFRESH_SECONDS, Reason.OUT_OF_RANGE)
    );
  }

  @Test
  void nullTextsOfARestoredFormBecomeEmpty() {
    CustomStateCardForm form = new CustomStateCardForm(null, null, null, null, null, false, false, null, null, null, null,
        null, null, null, null, null, null, null, null, null);

    assertThat(form.title()).isEmpty();
    assertThat(form.headers()).isEmpty();
    assertThat(form.rules()).isEmpty();
    assertThat(form.timeoutSeconds()).isEmpty();
  }

  @Test
  void formSurvivesTheJsonRoundTripOfTheSavedInstanceState() {
    CustomStateCardForm form = CustomStateCardForm.of(FULL_CARD);

    CustomStateCardForm restored = GsonHelper.GSON.fromJson(GsonHelper.GSON.toJson(form), CustomStateCardForm.class);

    assertThat(restored).isEqualTo(form);
  }

  @Test
  void newRule() {
    assertThat(CustomStateCardForm.newRule()).isEqualTo(new Rule("", RuleOperator.EQUALS, "", CardState.GREEN));
  }

  @Test
  void find() {
    List<CustomStateCard> cards = cards(3);

    assertThat(CustomStateCardForm.find(cards, "id-1")).contains(cards.get(1));
    assertThat(CustomStateCardForm.find(cards, "unknown")).isEmpty();
  }

  @Test
  void canAddUpToTheLimit() {
    assertThat(CustomStateCardForm.canAdd(List.of())).isTrue();
    assertThat(CustomStateCardForm.canAdd(cards(CustomStateCards.MAX_CARDS - 1))).isTrue();
    assertThat(CustomStateCardForm.canAdd(cards(CustomStateCards.MAX_CARDS))).isFalse();
  }

  @Test
  void saveAppendsANewCard() {
    List<CustomStateCard> cards = cards(2);
    CustomStateCard added = card("id-new", "New");

    assertThat(ids(CustomStateCardForm.save(cards, added))).containsExactly("id-0", "id-1", "id-new");
    assertThat(ids(cards)).containsExactly("id-0", "id-1");
  }

  @Test
  void saveReplacesTheCardWithTheSameId() {
    List<CustomStateCard> cards = cards(3);
    CustomStateCard changed = card("id-1", "Changed");

    assertThat(CustomStateCardForm.save(cards, changed)).containsExactly(cards.get(0), changed, cards.get(2));
  }

  @Test
  void saveDoesNotAppendAtTheLimit() {
    List<CustomStateCard> cards = cards(CustomStateCards.MAX_CARDS);

    assertThat(CustomStateCardForm.save(cards, card("id-new", "New"))).isEqualTo(cards);
    int lastIndex = CustomStateCards.MAX_CARDS - 1;
    assertThat(CustomStateCardForm.save(cards, card("id-" + lastIndex, "Changed")).get(lastIndex).title()).isEqualTo("Changed");
  }

  @Test
  void delete() {
    List<CustomStateCard> cards = cards(3);

    assertThat(ids(CustomStateCardForm.delete(cards, "id-1"))).containsExactly("id-0", "id-2");
    assertThat(ids(CustomStateCardForm.delete(cards, "unknown"))).containsExactly("id-0", "id-1", "id-2");
  }

  @Test
  void moveUp() {
    List<CustomStateCard> cards = cards(3);

    assertThat(ids(CustomStateCardForm.moveUp(cards, "id-2"))).containsExactly("id-0", "id-2", "id-1");
    assertThat(ids(CustomStateCardForm.moveUp(cards, "id-0"))).containsExactly("id-0", "id-1", "id-2");
    assertThat(ids(CustomStateCardForm.moveUp(cards, "unknown"))).containsExactly("id-0", "id-1", "id-2");
    assertThat(CustomStateCardForm.canMoveUp(cards, "id-0")).isFalse();
    assertThat(CustomStateCardForm.canMoveUp(cards, "id-1")).isTrue();
    assertThat(CustomStateCardForm.canMoveUp(cards, "unknown")).isFalse();
  }

  @Test
  void moveDown() {
    List<CustomStateCard> cards = cards(3);

    assertThat(ids(CustomStateCardForm.moveDown(cards, "id-0"))).containsExactly("id-1", "id-0", "id-2");
    assertThat(ids(CustomStateCardForm.moveDown(cards, "id-2"))).containsExactly("id-0", "id-1", "id-2");
    assertThat(ids(CustomStateCardForm.moveDown(cards, "unknown"))).containsExactly("id-0", "id-1", "id-2");
    assertThat(CustomStateCardForm.canMoveDown(cards, "id-2")).isFalse();
    assertThat(CustomStateCardForm.canMoveDown(cards, "id-1")).isTrue();
    assertThat(CustomStateCardForm.canMoveDown(cards, "unknown")).isFalse();
  }

  @Test
  void duplicateInsertsACopyWithNewIdAndTitleSuffixAfterTheOriginal() {
    List<CustomStateCard> cards = List.of(card("id-0", "Title 0"), FULL_CARD, card("id-2", "Title 2"));

    List<CustomStateCard> result = CustomStateCardForm.duplicate(cards, "id-1", "id-copy", " (copy)");

    assertThat(ids(result)).containsExactly("id-0", "id-1", "id-copy", "id-2");
    CustomStateCard copy = result.get(2);
    assertThat(copy.title()).isEqualTo("Monitoring (copy)");
    assertThat(CustomStateCardForm.of(copy)).isEqualTo(new CustomStateCardForm(
        "id-copy",
        "Monitoring (copy)",
        FULL_CARD.titlePath(),
        FULL_CARD.titleFormat(),
        FULL_CARD.icon(),
        FULL_CARD.enabled(),
        FULL_CARD.onCallOnly(),
        FULL_CARD.url(),
        FULL_CARD.headers(),
        "15",
        "120",
        FULL_CARD.valuePath(),
        FULL_CARD.valueFormat(),
        FULL_CARD.detailPath(),
        FULL_CARD.detailFormat(),
        FULL_CARD.rules(),
        FULL_CARD.defaultState(),
        FULL_CARD.errorState(),
        FULL_CARD.linkPath(),
        FULL_CARD.linkUrl()
    ));
  }

  @Test
  void duplicateShortensTheTitleSoThatTheSuffixFits() {
    List<CustomStateCard> cards = List.of(card("id-0", "x".repeat(38)));

    String title = CustomStateCardForm.duplicate(cards, "id-0", "id-copy", " (copy)").get(1).title();

    assertThat(title).isEqualTo("x".repeat(33) + " (copy)").hasSize(40);
  }

  @Test
  void duplicateIsIgnoredForAnUnknownCardAndAtTheLimit() {
    List<CustomStateCard> full = cards(CustomStateCards.MAX_CARDS);

    assertThat(CustomStateCardForm.duplicate(full, "id-0", "id-copy", " (copy)")).isEqualTo(full);
    assertThat(CustomStateCardForm.duplicate(cards(2), "unknown", "id-copy", " (copy)")).isEqualTo(cards(2));
  }

  @Test
  void setEnabled() {
    List<CustomStateCard> cards = cards(2);

    List<CustomStateCard> result = CustomStateCardForm.setEnabled(cards, "id-1", false);

    assertThat(result.get(0)).isEqualTo(cards.get(0));
    assertThat(result.get(1).enabled()).isFalse();
    assertThat(CustomStateCardForm.setEnabled(result, "id-1", true)).isEqualTo(cards);
  }

  @ParameterizedTest
  @CsvSource({
      "https://monitoring.example.org/api/v1/summary?team=a, monitoring.example.org",
      "' https://example.org:8443/a ', example.org",
      "not a url, not a url",
      "/api/v1, /api/v1"
  })
  void host(String url, String expectedHost) {
    assertThat(CustomStateCardForm.host(url)).isEqualTo(expectedHost);
  }

  @Test
  void prettyBodyFormatsJsonObjectsAndArrays() {
    assertThat(CustomStateCardForm.prettyBody("{\"status\":\"UP\",\"url\":\"https://example.org/?a=1&b=<2>\"}"))
        .isEqualTo("{\n  \"status\": \"UP\",\n  \"url\": \"https://example.org/?a=1&b=<2>\"\n}");
    assertThat(CustomStateCardForm.prettyBody(" [1,2] ")).isEqualTo("[\n  1,\n  2\n]");
  }

  @ParameterizedTest
  @ValueSource(strings = {"<html>not json</html>", "OK", "3", "{ \"status\":", "[1, 2"})
  void prettyBodyKeepsOtherContentAsReceived(String body) {
    assertThat(CustomStateCardForm.prettyBody(body)).isEqualTo(body);
  }

  @Test
  void prettyBodyWithoutBodyIsEmpty() {
    assertThat(CustomStateCardForm.prettyBody(null)).isEmpty();
    assertThat(CustomStateCardForm.prettyBody("")).isEmpty();
  }

  @Test
  void prettyBodyIsCut() {
    String atLimit = "x".repeat(CustomStateCardForm.MAX_BODY_LENGTH);

    assertThat(CustomStateCardForm.prettyBody(atLimit)).isEqualTo(atLimit);
    assertThat(CustomStateCardForm.prettyBody(atLimit + "y")).isEqualTo(atLimit + "…");
  }

  private static CustomStateCardForm form(CustomStateCardForm base, String title, String url, String timeoutSeconds, String refreshSeconds) {
    return new CustomStateCardForm(
        base.id(),
        title,
        "",
        "{value}",
        base.icon(),
        base.enabled(),
        base.onCallOnly(),
        url,
        base.headers(),
        timeoutSeconds,
        refreshSeconds,
        base.valuePath(),
        base.valueFormat(),
        base.detailPath(),
        base.detailFormat(),
        base.rules(),
        base.defaultState(),
        base.errorState(),
        base.linkPath(),
        base.linkUrl()
    );
  }

  private static List<String> ids(List<CustomStateCard> cards) {
    return cards.stream().map(CustomStateCard::id).collect(Collectors.toList());
  }

  @ParameterizedTest
  @CsvSource({
      // size, index, offset, movable
      "3, 0, -1, false",
      "3, 0, 1, true",
      "3, 1, -1, true",
      "3, 1, 1, true",
      "3, 2, -1, true",
      "3, 2, 1, false",
      "1, 0, -1, false",
      "1, 0, 1, false",
      "3, -1, 1, false",
      "3, 3, -1, false",
      "0, 0, 1, false"
  })
  void canMove(int size, int index, int offset, boolean movable) {
    assertThat(CustomStateCardForm.canMove(size, index, offset)).isEqualTo(movable);
  }

  private static List<CustomStateCard> cards(int count) {
    return IntStream.range(0, count).mapToObj(i -> card("id-" + i, "Title " + i)).collect(Collectors.toList());
  }

  private static CustomStateCard card(String id, String title) {
    return new CustomStateCard(id, title, "", "{value}", CardIcon.GENERIC, true, false, "https://example.org/" + id, List.of(), 10, 60,
        "", "{value}", "", "{value}", List.of(), CardState.OFF, CardState.RED, "", "");
  }
}
