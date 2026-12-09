package com.github.frimtec.android.pikettassist.domain;

import java.util.List;

/**
 * User-defined state card for the overview tab. The card polls a REST resource
 * and maps fields of the JSON response to the card elements.
 * <p>
 * Optional texts are never null. An empty string means "not configured".
 */
public record CustomStateCard(
    String id,
    String title,
    String titlePath,
    String titleFormat,
    CardIcon icon,
    boolean enabled,
    boolean onCallOnly,
    String url,
    List<Header> headers,
    int timeoutSeconds,
    int refreshSeconds,
    String valuePath,
    String valueFormat,
    String detailPath,
    String detailFormat,
    List<Rule> rules,
    CardState defaultState,
    CardState errorState,
    String linkPath,
    String linkUrl
) {

  public static final int TITLE_MAX_LENGTH = 40;
  public static final int MAX_HEADERS = 10;
  public static final int MAX_RULES = 10;

  public static final int TIMEOUT_SECONDS_MIN = 1;
  public static final int TIMEOUT_SECONDS_MAX = 30;
  public static final int TIMEOUT_SECONDS_DEFAULT = 10;

  public static final int REFRESH_SECONDS_MIN = 30;
  public static final int REFRESH_SECONDS_MAX = 3600;
  public static final int REFRESH_SECONDS_DEFAULT = 60;

  public static final String FORMAT_PLACEHOLDER = "{value}";
  /**
   * Placeholder for the value as readable text, for example <code>CLEARING_NORMAL</code> as <code>Clearing normal</code>.
   */
  public static final String FORMAT_PLACEHOLDER_SENTENCE = "{value:sentence}";
  public static final CardIcon ICON_DEFAULT = CardIcon.GENERIC;
  public static final CardState DEFAULT_STATE_DEFAULT = CardState.OFF;
  public static final CardState ERROR_STATE_DEFAULT = CardState.RED;

  public CustomStateCard {
    id = nullToEmpty(id);
    title = nullToEmpty(title);
    titlePath = nullToEmpty(titlePath);
    titleFormat = nullToEmpty(titleFormat);
    url = nullToEmpty(url);
    headers = headers == null ? List.of() : List.copyOf(headers);
    valuePath = nullToEmpty(valuePath);
    valueFormat = nullToEmpty(valueFormat);
    detailPath = nullToEmpty(detailPath);
    detailFormat = nullToEmpty(detailFormat);
    rules = rules == null ? List.of() : List.copyOf(rules);
    linkPath = nullToEmpty(linkPath);
    linkUrl = nullToEmpty(linkUrl);
  }

  /**
   * @return the path the rule is evaluated on: the path of the rule, or the value path if the rule has none
   */
  public String effectivePath(Rule rule) {
    return rule.path().isEmpty() ? valuePath : rule.path();
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }

  /**
   * Extra request header.
   */
  public record Header(String name, String value) {

    public Header {
      name = nullToEmpty(name);
      value = nullToEmpty(value);
    }
  }

  /**
   * Rule that maps the value selected by its path to a card state. An empty path means the value path
   * of the card. A rule without operator or without state (both unknown to this app version) never matches.
   */
  public record Rule(String path, RuleOperator operator, String operand, CardState state) {

    public Rule {
      path = nullToEmpty(path);
      operand = nullToEmpty(operand);
    }
  }
}
