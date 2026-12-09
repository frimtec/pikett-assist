package com.github.frimtec.android.pikettassist.service.customstate;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.frimtec.android.pikettassist.domain.CardTemplateInfo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

class CardCatalogFilterTest {

  private static final CardTemplateInfo GITHUB = template("github", "GitHub status", "Public status page of github.com", "global", "GitHub", "Status page", List.of("git", "statuspage"), "1.0.0");
  private static final CardTemplateInfo ATLASSIAN = template("atlassian", "atlassian status", "Jira and Confluence", "global", "Atlassian", "Status page", List.of("ticketing"), "");
  private static final CardTemplateInfo SBB = template("sbb", "SBB incidents", "Open incidents", "CH", "SBB", "Ticketing", List.of(), "1.2.0");
  private static final CardTemplateInfo DB = template("db", "Bahn monitoring", "Monitoring summary", "DE", "Deutsche Bahn", "Monitoring", List.of("grafana"), "");
  private static final CardTemplateInfo FUTURE = template("future", "Future card", "Needs a newer app", "AT", "Future", "Experimental", List.of(), "9.0.0");

  private static final List<CardTemplateInfo> TEMPLATES = List.of(SBB, GITHUB, FUTURE, DB, ATLASSIAN);

  private final CardCatalogFilter filter = new CardCatalogFilter("1.2.0-oss");

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"  "})
  void emptyQueryMatchesAllCompatibleSortedByTitle(String query) {
    assertThat(filter.filter(TEMPLATES, query, null, null)).containsExactly(ATLASSIAN, DB, GITHUB, SBB);
  }

  @Test
  void queryMatchesTitleCaseInsensitive() {
    assertThat(filter.filter(TEMPLATES, "GITHUB", null, null)).containsExactly(GITHUB);
  }

  @Test
  void queryMatchesDescription() {
    assertThat(filter.filter(TEMPLATES, "confluence", null, null)).containsExactly(ATLASSIAN);
  }

  @Test
  void queryMatchesCompany() {
    assertThat(filter.filter(TEMPLATES, "deutsche", null, null)).containsExactly(DB);
  }

  @Test
  void queryMatchesCategory() {
    assertThat(filter.filter(TEMPLATES, "status page", null, null)).containsExactly(ATLASSIAN, GITHUB);
  }

  @Test
  void queryMatchesTags() {
    assertThat(filter.filter(TEMPLATES, "grafana", null, null)).containsExactly(DB);
  }

  @Test
  void queryMatchesPartialWords() {
    assertThat(filter.filter(TEMPLATES, "incid", null, null)).containsExactly(SBB);
  }

  @Test
  void allQueryWordsHaveToMatch() {
    assertThat(filter.filter(TEMPLATES, " ticketing  atlassian ", null, null)).containsExactly(ATLASSIAN);
    assertThat(filter.filter(TEMPLATES, "ticketing grafana", null, null)).isEmpty();
  }

  @Test
  void queryWordsCanMatchDifferentFields() {
    assertThat(filter.filter(TEMPLATES, "sbb ticketing", null, null)).containsExactly(SBB);
  }

  @Test
  void queryDoesNotMatchIncompatibleTemplates() {
    assertThat(filter.filter(TEMPLATES, "future", null, null)).isEmpty();
  }

  @Test
  void countryFilter() {
    assertThat(filter.filter(TEMPLATES, null, "CH", null)).containsExactly(SBB);
    assertThat(filter.filter(TEMPLATES, null, "global", null)).containsExactly(ATLASSIAN, GITHUB);
    assertThat(filter.filter(TEMPLATES, null, "FR", null)).isEmpty();
  }

  @Test
  void categoryFilter() {
    assertThat(filter.filter(TEMPLATES, null, null, "Status page")).containsExactly(ATLASSIAN, GITHUB);
    assertThat(filter.filter(TEMPLATES, null, null, "Experimental")).isEmpty();
  }

  @Test
  void queryAndFiltersCombined() {
    assertThat(filter.filter(TEMPLATES, "git", "global", "Status page")).containsExactly(GITHUB);
    assertThat(filter.filter(TEMPLATES, "git", "CH", "Status page")).isEmpty();
  }

  @Test
  void countriesAreDistinctSortedAndCompatibleOnly() {
    assertThat(filter.countries(TEMPLATES)).containsExactly("CH", "DE", "global");
  }

  @Test
  void categoriesAreDistinctSortedNonEmptyAndCompatibleOnly() {
    CardTemplateInfo withoutCategory = template("none", "None", "", "global", "", "", List.of(), "");

    assertThat(filter.categories(List.of(SBB, GITHUB, ATLASSIAN, DB, FUTURE, withoutCategory)))
        .containsExactly("Monitoring", "Status page", "Ticketing");
  }

  @Test
  void sortByTitleThenId() {
    CardTemplateInfo b = template("b", "Same", "", "global", "", "", List.of(), "");
    CardTemplateInfo a = template("a", "same", "", "global", "", "", List.of(), "");

    assertThat(filter.filter(List.of(b, a), null, null, null)).containsExactly(a, b);
  }

  @ParameterizedTest
  @CsvSource({
      "1.2.0-oss, 1.2.0, true",
      "1.2.0, 1.2.0, true",
      "1.2.0, 1.1.9, true",
      "1.2.0, 1.2.1, false",
      "1.2.0, 2.0, false",
      "1.2.0, 1.2, true",
      "1.2.0, 1.2.0-beta, true",
      "1.2.0, not-a-version, true",
      "1.2.0, '', true",
      "not-a-version, 9.0.0, true",
      "'', 9.0.0, true",
      "0.0.0, 9.0.0, true",
      "0.0.0-oss, 9.0.0, true"
  })
  void minAppVersion(String appVersion, String minAppVersion, boolean compatible) {
    CardTemplateInfo template = template("a", "A", "", "global", "", "", List.of(), minAppVersion);

    assertThat(new CardCatalogFilter(appVersion).isCompatible(template)).isEqualTo(compatible);
  }

  @Test
  void nullAppVersionAcceptsAll() {
    assertThat(new CardCatalogFilter(null).filter(TEMPLATES, null, null, null)).contains(FUTURE);
  }

  private static CardTemplateInfo template(
      String id,
      String title,
      String description,
      String country,
      String company,
      String category,
      List<String> tags,
      String minAppVersion
  ) {
    return new CardTemplateInfo(id, title, description, country, company, category, tags, "en", "author", false, "", "", minAppVersion, "2026-12-08", "cards/" + id + ".json", "");
  }
}
