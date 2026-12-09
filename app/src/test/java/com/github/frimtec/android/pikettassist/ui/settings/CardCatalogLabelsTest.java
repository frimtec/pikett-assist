package com.github.frimtec.android.pikettassist.ui.settings;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Locale;

class CardCatalogLabelsTest {

  private static final String INTERNATIONAL = "International";

  @Test
  void countryNameInDisplayLocale() {
    assertThat(CardCatalogLabels.countryName("CH", INTERNATIONAL, Locale.ENGLISH)).isEqualTo("Switzerland");
    assertThat(CardCatalogLabels.countryName("CH", INTERNATIONAL, Locale.GERMAN)).isEqualTo("Schweiz");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"global"})
  void countryNameOfGlobal(String code) {
    assertThat(CardCatalogLabels.countryName(code, INTERNATIONAL, Locale.ENGLISH)).isEqualTo(INTERNATIONAL);
  }

  @Test
  void countryNameOfInvalidCodeIsTheCode() {
    assertThat(CardCatalogLabels.countryName("C-H", INTERNATIONAL, Locale.ENGLISH)).isEqualTo("C-H");
  }

  @Test
  void sortCountriesGlobalFirstThenByName() {
    List<String> sorted = CardCatalogLabels.sortCountries(
        List.of("DE", "global", "CH", "AT"),
        code -> CardCatalogLabels.countryName(code, INTERNATIONAL, Locale.GERMAN),
        Locale.GERMAN
    );

    // Deutschland, Österreich, Schweiz: the collator sorts the umlaut like an O
    assertThat(sorted).containsExactly("global", "DE", "AT", "CH");
  }

  @Test
  void companyAndCountry() {
    assertThat(CardCatalogLabels.companyAndCountry("GitHub", "International", "%1$s · %2$s")).isEqualTo("GitHub · International");
    assertThat(CardCatalogLabels.companyAndCountry(" SBB ", "Switzerland", "%1$s · %2$s")).isEqualTo("SBB · Switzerland");
    assertThat(CardCatalogLabels.companyAndCountry("", "Switzerland", "%1$s · %2$s")).isEqualTo("Switzerland");
    assertThat(CardCatalogLabels.companyAndCountry(null, "Switzerland", "%1$s · %2$s")).isEqualTo("Switzerland");
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://www.githubstatus.com/api", "http://example.org/docs", " HTTPS://example.org "})
  void documentationLinkAllowsWebUrls(String link) {
    assertThat(CardCatalogLabels.documentationLink(link)).isEqualTo(link.trim());
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "javascript:alert(1)", "file:///sdcard/a", "intent://x#Intent;end", "www.example.org", "https://", "http://exa mple.org"})
  void documentationLinkRejectsOtherLinks(String link) {
    assertThat(CardCatalogLabels.documentationLink(link)).isNull();
  }
}
