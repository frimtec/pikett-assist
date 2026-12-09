package com.github.frimtec.android.pikettassist.service.customstate;

import com.github.frimtec.android.pikettassist.domain.CardTemplateInfo;
import com.vdurmont.semver4j.Semver;
import com.vdurmont.semver4j.Semver.SemverType;
import com.vdurmont.semver4j.SemverException;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Search and filters of the card catalog. Templates that need a newer app are never part of a result.
 */
public class CardCatalogFilter {

  private static final Comparator<CardTemplateInfo> BY_TITLE = Comparator
      .comparing(CardTemplateInfo::title, String.CASE_INSENSITIVE_ORDER)
      .thenComparing(CardTemplateInfo::id);

  private final Semver appVersion;

  /**
   * @param appVersion version name of the app, a flavor suffix such as "-oss" is ignored.
   *                   A version that can't be parsed or the version of a local build (0.0.0) accepts all templates.
   */
  public CardCatalogFilter(String appVersion) {
    Semver version = semver(appVersion);
    this.appVersion = version != null && !version.isEqualTo("0.0.0") ? version : null;
  }

  /**
   * @param query    words separated by white space, all have to match, case-insensitive. Null or blank matches all.
   * @param country  country code to match, null for all
   * @param category category to match, null for all
   * @return the matching compatible templates sorted by title
   */
  public List<CardTemplateInfo> filter(List<CardTemplateInfo> templates, String query, String country, String category) {
    List<String> words = query == null || query.isBlank()
        ? List.of()
        : Arrays.asList(query.trim().toLowerCase(Locale.ROOT).split("\\s+"));
    return compatible(templates)
        .filter(template -> country == null || country.equals(template.country()))
        .filter(template -> category == null || category.equals(template.category()))
        .filter(template -> matches(template, words))
        .sorted(BY_TITLE)
        .collect(Collectors.toList());
  }

  /**
   * @return the distinct countries of the compatible templates, sorted
   */
  public List<String> countries(List<CardTemplateInfo> templates) {
    return distinct(templates, CardTemplateInfo::country);
  }

  /**
   * @return the distinct non-empty categories of the compatible templates, sorted case-insensitive
   */
  public List<String> categories(List<CardTemplateInfo> templates) {
    return distinct(templates, CardTemplateInfo::category);
  }

  /**
   * @return true if the app version is at least the minimal app version of the template, or one of both can't be parsed
   */
  public boolean isCompatible(CardTemplateInfo template) {
    if (appVersion == null || template.minAppVersion().isEmpty()) {
      return true;
    }
    Semver minAppVersion = semver(template.minAppVersion());
    return minAppVersion == null || !minAppVersion.isGreaterThan(appVersion);
  }

  private Stream<CardTemplateInfo> compatible(List<CardTemplateInfo> templates) {
    return templates.stream().filter(this::isCompatible);
  }

  private List<String> distinct(List<CardTemplateInfo> templates, Function<CardTemplateInfo, String> property) {
    return compatible(templates)
        .map(property)
        .filter(value -> !value.isEmpty())
        .distinct()
        .sorted(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()))
        .collect(Collectors.toList());
  }

  private static boolean matches(CardTemplateInfo template, List<String> words) {
    if (words.isEmpty()) {
      return true;
    }
    String text = Stream.concat(
            Stream.of(template.title(), template.description(), template.company(), template.category()),
            template.tags().stream()
        )
        .filter(Objects::nonNull)
        .map(value -> value.toLowerCase(Locale.ROOT))
        .reduce("", (a, b) -> a + '\n' + b);
    return words.stream().allMatch(text::contains);
  }

  /**
   * @return the version without pre-release suffix and build, null if it can't be parsed
   */
  private static Semver semver(String version) {
    if (version == null || version.isBlank()) {
      return null;
    }
    try {
      return new Semver(version.trim(), SemverType.LOOSE).withClearedSuffixAndBuild();
    } catch (SemverException e) {
      return null;
    }
  }
}
