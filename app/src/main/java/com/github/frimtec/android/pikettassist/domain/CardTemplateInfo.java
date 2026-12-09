package com.github.frimtec.android.pikettassist.domain;

import java.util.List;

/**
 * Index entry of a prepared custom state card in the card catalog: the metadata of the template,
 * its location relative to the catalog base URL, and the SHA-256 of the template file.
 * <p>
 * Texts are never null. An empty string means "not given".
 *
 * @param country ISO 3166-1 alpha-2 code in upper case, or {@link #COUNTRY_GLOBAL}
 * @param sha256  SHA-256 of the template file, 64 hex digits in lower case
 */
public record CardTemplateInfo(
    String id,
    String title,
    String description,
    String country,
    String company,
    String category,
    List<String> tags,
    String language,
    String author,
    boolean requiresAuth,
    String setupNotes,
    String documentation,
    String minAppVersion,
    String updated,
    String path,
    String sha256
) {

  public static final String COUNTRY_GLOBAL = "global";

  public CardTemplateInfo {
    id = nullToEmpty(id);
    title = nullToEmpty(title);
    description = nullToEmpty(description);
    country = nullToEmpty(country);
    company = nullToEmpty(company);
    category = nullToEmpty(category);
    tags = tags == null ? List.of() : List.copyOf(tags);
    language = nullToEmpty(language);
    author = nullToEmpty(author);
    setupNotes = nullToEmpty(setupNotes);
    documentation = nullToEmpty(documentation);
    minAppVersion = nullToEmpty(minAppVersion);
    updated = nullToEmpty(updated);
    path = nullToEmpty(path);
    sha256 = nullToEmpty(sha256);
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}
