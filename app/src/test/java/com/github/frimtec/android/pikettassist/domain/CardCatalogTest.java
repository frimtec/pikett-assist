package com.github.frimtec.android.pikettassist.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

class CardCatalogTest {

  private static final String SHA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

  private static final String EXAMPLE = """
      {
        "version": 1,
        "generated": "2026-12-08T10:00:00Z",
        "templates": [
          {
            "id": "github-status",
            "title": "GitHub status",
            "description": "Overall status of github.com from the public status page.",
            "country": "global",
            "company": "GitHub",
            "category": "Status page",
            "tags": ["git", "statuspage"],
            "language": "en",
            "author": "frimtec",
            "requiresAuth": false,
            "setupNotes": "No changes needed.",
            "documentation": "https://www.githubstatus.com/api",
            "minAppVersion": "1.0.0",
            "updated": "2026-12-08",
            "path": "cards/global/github/github-status.json",
            "sha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
          }
        ]
      }
      """;

  @Test
  void parseExample() {
    Optional<CardCatalog> catalog = CardCatalog.parse(JsonParser.parseString(EXAMPLE));

    assertThat(catalog).contains(new CardCatalog(List.of(new CardTemplateInfo(
        "github-status",
        "GitHub status",
        "Overall status of github.com from the public status page.",
        "global",
        "GitHub",
        "Status page",
        List.of("git", "statuspage"),
        "en",
        "frimtec",
        false,
        "No changes needed.",
        "https://www.githubstatus.com/api",
        "1.0.0",
        "2026-12-08",
        "cards/global/github/github-status.json",
        SHA
    )), false));
  }

  @Test
  void parseMinimalEntryAppliesDefaults() {
    CardTemplateInfo template = parse(index(entry("a", "A", ""))).templates().get(0);

    assertThat(template.description()).isEmpty();
    assertThat(template.country()).isEqualTo(CardTemplateInfo.COUNTRY_GLOBAL);
    assertThat(template.company()).isEmpty();
    assertThat(template.category()).isEmpty();
    assertThat(template.tags()).isEmpty();
    assertThat(template.requiresAuth()).isFalse();
    assertThat(template.setupNotes()).isEmpty();
    assertThat(template.minAppVersion()).isEmpty();
  }

  @Test
  void parseIgnoresUnknownMembers() {
    String json = "{\"version\": 1, \"future\": [1], \"templates\": [" + entry("a", "A", ", \"future\": {\"x\": 1}") + "]}";

    assertThat(parse(json).templates()).extracting(CardTemplateInfo::id).containsExactly("a");
  }

  @Test
  void parseToleratesWrongTypes() {
    String members = ", \"description\": {}, \"tags\": \"git\", \"requiresAuth\": \"yes\", \"country\": 41";

    CardTemplateInfo template = parse(index(entry("a", "A", members))).templates().get(0);

    assertThat(template.description()).isEmpty();
    assertThat(template.tags()).isEmpty();
    assertThat(template.requiresAuth()).isFalse();
    assertThat(template.country()).isEqualTo(CardTemplateInfo.COUNTRY_GLOBAL);
  }

  @Test
  void parseNormalizesCountry() {
    CardCatalog catalog = parse(index(
        entry("a", "A", ", \"country\": \"ch\""),
        entry("b", "B", ", \"country\": \"GLOBAL\""),
        entry("c", "C", ", \"country\": \"CHE\""),
        entry("d", "D", ", \"country\": \" de \"")
    ));

    assertThat(catalog.templates()).extracting(CardTemplateInfo::country).containsExactly("CH", "global", "global", "DE");
  }

  @Test
  void parseTagsSkipsBlankAndNonPrimitive() {
    CardTemplateInfo template = parse(index(entry("a", "A", ", \"tags\": [\" git \", \"\", {}, [], 7]"))).templates().get(0);

    assertThat(template.tags()).containsExactly("git", "7");
  }

  @Test
  void parseLimitsTags() {
    String tags = IntStream.range(0, CardCatalog.MAX_TAGS + 5).mapToObj(i -> "\"t" + i + "\"").collect(Collectors.joining(","));

    CardTemplateInfo template = parse(index(entry("a", "A", ", \"tags\": [" + tags + "]"))).templates().get(0);

    assertThat(template.tags()).hasSize(CardCatalog.MAX_TAGS);
  }

  @Test
  void parseDropsIncompleteEntries() {
    CardCatalog catalog = parse(index(
        "{\"title\": \"No id\", \"path\": \"cards/a.json\", \"sha256\": \"" + SHA + "\"}",
        "{\"id\": \"no-title\", \"path\": \"cards/a.json\", \"sha256\": \"" + SHA + "\"}",
        "{\"id\": \"no-path\", \"title\": \"T\", \"sha256\": \"" + SHA + "\"}",
        "{\"id\": \"no-sha\", \"title\": \"T\", \"path\": \"cards/a.json\"}",
        "{\"id\": \"bad-sha\", \"title\": \"T\", \"path\": \"cards/a.json\", \"sha256\": \"xyz\"}",
        "{\"id\": \" \", \"title\": \"T\", \"path\": \"cards/a.json\", \"sha256\": \"" + SHA + "\"}",
        "\"no object\"",
        entry("ok", "OK", "")
    ));

    assertThat(catalog.templates()).extracting(CardTemplateInfo::id).containsExactly("ok");
  }

  @Test
  void parseNormalizesShaToLowerCase() {
    String json = index("{\"id\": \"a\", \"title\": \"A\", \"path\": \"cards/a.json\", \"sha256\": \"" + SHA.toUpperCase() + "\"}");

    assertThat(parse(json).templates().get(0).sha256()).isEqualTo(SHA);
  }

  @Test
  void parseDropsDuplicateIds() {
    CardCatalog catalog = parse(index(entry("a", "First", ""), entry("a", "Second", ""), entry("b", "Third", "")));

    assertThat(catalog.templates()).extracting(CardTemplateInfo::title).containsExactly("First", "Third");
  }

  @Test
  void parseLimitsEntries() {
    String[] entries = IntStream.range(0, CardCatalog.MAX_TEMPLATES + 10).mapToObj(i -> entry("id-" + i, "T", "")).toArray(String[]::new);

    CardCatalog catalog = parse(index(entries));

    assertThat(catalog.templates()).hasSize(CardCatalog.MAX_TEMPLATES);
    assertThat(catalog.templates().get(0).id()).isEqualTo("id-0");
  }

  @Test
  void parseNewerVersionRequiresAppUpdate() {
    String json = "{\"version\": 2, \"templates\": [" + entry("a", "A", "") + "]}";

    assertThat(parse(json)).isEqualTo(new CardCatalog(List.of(), true));
  }

  @Test
  void parseWithoutTemplatesIsEmpty() {
    assertThat(parse("{\"version\": 1}")).isEqualTo(new CardCatalog(List.of(), false));
    assertThat(parse("{\"version\": 1, \"templates\": {}}")).isEqualTo(new CardCatalog(List.of(), false));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "[]",
      "\"text\"",
      "{}",
      "{\"version\": 0, \"templates\": []}",
      "{\"version\": \"1\", \"templates\": []}"
  })
  void parseInvalidDocument(String json) {
    assertThat(CardCatalog.parse(JsonParser.parseString(json))).isEmpty();
  }

  @Test
  void parseNull() {
    assertThat(CardCatalog.parse(null)).isEmpty();
  }

  @Test
  void recordNormalizesNulls() {
    CardTemplateInfo template = new CardTemplateInfo(null, null, null, null, null, null, null, null, null, false, null, null, null, null, null, null);

    assertThat(template.id()).isEmpty();
    assertThat(template.tags()).isEmpty();
    assertThat(template.sha256()).isEmpty();
    assertThat(new CardCatalog(null, false).templates()).isEmpty();
  }

  private static CardCatalog parse(String json) {
    return CardCatalog.parse(JsonParser.parseString(json)).orElseThrow();
  }

  private static String index(String... entries) {
    return "{\"version\": 1, \"templates\": [" + String.join(",", entries) + "]}";
  }

  private static String entry(String id, String title, String furtherMembers) {
    return "{\"id\": \"" + id + "\", \"title\": \"" + title + "\", \"path\": \"cards/" + id + ".json\", \"sha256\": \"" + SHA + "\"" + furtherMembers + "}";
  }
}
