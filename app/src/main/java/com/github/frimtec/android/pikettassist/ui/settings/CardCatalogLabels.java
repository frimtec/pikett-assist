package com.github.frimtec.android.pikettassist.ui.settings;

import com.github.frimtec.android.pikettassist.domain.CardTemplateInfo;

import java.net.URI;
import java.net.URISyntaxException;
import java.text.Collator;
import java.util.Comparator;
import java.util.IllformedLocaleException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Texts and choices of the card catalog screen. No Android types, so it is unit tested.
 */
final class CardCatalogLabels {

  private static final Set<String> WEB_SCHEMES = Set.of("http", "https");

  private CardCatalogLabels() {
  }

  /**
   * @param code          upper case ISO 3166-1 alpha-2 code or {@link CardTemplateInfo#COUNTRY_GLOBAL}
   * @param international name of {@link CardTemplateInfo#COUNTRY_GLOBAL}
   * @return the name of the country in the display locale, the code if the locale knows no name for it
   */
  static String countryName(String code, String international, Locale displayLocale) {
    if (code == null || code.isEmpty() || CardTemplateInfo.COUNTRY_GLOBAL.equals(code)) {
      return international;
    }
    try {
      String name = new Locale.Builder().setRegion(code).build().getDisplayCountry(displayLocale);
      return name.isEmpty() ? code : name;
    } catch (IllformedLocaleException e) {
      return code;
    }
  }

  /**
   * @return the countries ordered for the filter: {@link CardTemplateInfo#COUNTRY_GLOBAL} first, then by name
   */
  static List<String> sortCountries(List<String> codes, Function<String, String> name, Locale displayLocale) {
    Collator collator = Collator.getInstance(displayLocale);
    return codes.stream()
        .sorted(Comparator.<String, Boolean>comparing(code -> !CardTemplateInfo.COUNTRY_GLOBAL.equals(code))
            .thenComparing(name, collator)
            .thenComparing(Comparator.naturalOrder()))
        .collect(Collectors.toList());
  }

  /**
   * @return the company and the country for a list row, only the country if there is no company
   */
  static String companyAndCountry(String company, String countryName, String format) {
    return company == null || company.isBlank() ? countryName : String.format(Locale.ROOT, format, company.trim(), countryName);
  }

  /**
   * @return the documentation link if it is an absolute http or https URL with a host, null otherwise
   */
  static String documentationLink(String link) {
    if (link == null || link.isBlank()) {
      return null;
    }
    try {
      URI uri = new URI(link.trim());
      String scheme = uri.getScheme();
      return scheme != null && WEB_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT)) && uri.getHost() != null ? uri.toString() : null;
    } catch (URISyntaxException e) {
      return null;
    }
  }
}
