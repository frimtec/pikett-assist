package com.github.frimtec.android.pikettassist.service.customstate;

import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.MAX_HEADERS;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.MAX_RULES;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.REFRESH_SECONDS_MAX;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.REFRESH_SECONDS_MIN;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_MAX;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TIMEOUT_SECONDS_MIN;
import static com.github.frimtec.android.pikettassist.domain.CustomStateCard.TITLE_MAX_LENGTH;

import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Header;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Validates a custom state card definition before it is saved.
 */
public final class CustomStateCardValidator {

  public enum Field {
    TITLE,
    TITLE_PATH,
    URL,
    HEADERS,
    HEADER_NAME,
    HEADER_VALUE,
    TIMEOUT_SECONDS,
    REFRESH_SECONDS,
    VALUE_PATH,
    DETAIL_PATH,
    LINK_PATH,
    RULES,
    RULE_PATH,
    RULE_OPERATOR,
    RULE_OPERAND,
    RULE_STATE,
    DEFAULT_STATE,
    ERROR_STATE,
    LINK_URL
  }

  public enum Reason {
    REQUIRED,
    TOO_LONG,
    TOO_MANY,
    OUT_OF_RANGE,
    NOT_HTTPS_URL,
    NOT_WEB_URL,
    INVALID_HEADER_NAME,
    INVALID_HEADER_VALUE,
    INVALID_PATH,
    INVALID_REGEX,
    NOT_A_NUMBER,
    NOT_ALLOWED
  }

  /**
   * @param field  the invalid field
   * @param index  zero-based row for header and rule fields, {@link #NO_INDEX} otherwise
   * @param reason why the field is invalid
   */
  public record Violation(Field field, int index, Reason reason) {

    public Violation(Field field, Reason reason) {
      this(field, NO_INDEX, reason);
    }
  }

  public static final int NO_INDEX = -1;

  private static final Pattern HEADER_NAME_PATTERN = Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");
  private static final Set<String> WEB_SCHEMES = Set.of("http", "https");
  private static final Set<String> SECURE_SCHEMES = Set.of("https");

  public List<Violation> validate(CustomStateCard card) {
    List<Violation> violations = new ArrayList<>();
    validateTitle(card, violations);
    validateUrl(card, violations);
    validateHeaders(card, violations);
    validateRanges(card, violations);
    validatePath(Field.TITLE_PATH, card.titlePath(), violations);
    validatePath(Field.VALUE_PATH, card.valuePath(), violations);
    validatePath(Field.DETAIL_PATH, card.detailPath(), violations);
    validatePath(Field.LINK_PATH, card.linkPath(), violations);
    validateRules(card, violations);
    validateStates(card, violations);
    if (!card.linkUrl().isBlank() && !isWebUrl(card.linkUrl().trim())) {
      violations.add(new Violation(Field.LINK_URL, Reason.NOT_WEB_URL));
    }
    return violations;
  }

  /**
   * @return true if the URL is a well-formed absolute <code>http</code> or <code>https</code> URL
   */
  static boolean isWebUrl(String url) {
    return isUrlWithScheme(url, WEB_SCHEMES);
  }

  private static void validatePath(Field field, String path, List<Violation> violations) {
    validatePath(field, NO_INDEX, path, violations);
  }

  private static void validatePath(Field field, int index, String path, List<Violation> violations) {
    try {
      FieldPath.parse(path);
    } catch (IllegalArgumentException e) {
      violations.add(new Violation(field, index, Reason.INVALID_PATH));
    }
  }

  private static void validateTitle(CustomStateCard card, List<Violation> violations) {
    String title = card.title().trim();
    if (title.isEmpty()) {
      violations.add(new Violation(Field.TITLE, Reason.REQUIRED));
    } else if (title.length() > TITLE_MAX_LENGTH) {
      violations.add(new Violation(Field.TITLE, Reason.TOO_LONG));
    }
  }

  private static void validateUrl(CustomStateCard card, List<Violation> violations) {
    String url = card.url().trim();
    if (url.isEmpty()) {
      violations.add(new Violation(Field.URL, Reason.REQUIRED));
    } else if (!isUrlWithScheme(url, SECURE_SCHEMES)) {
      violations.add(new Violation(Field.URL, Reason.NOT_HTTPS_URL));
    }
  }

  private static void validateHeaders(CustomStateCard card, List<Violation> violations) {
    List<Header> headers = card.headers();
    if (headers.size() > MAX_HEADERS) {
      violations.add(new Violation(Field.HEADERS, Reason.TOO_MANY));
    }
    for (int i = 0; i < headers.size(); i++) {
      Header header = headers.get(i);
      String name = header.name().trim();
      if (name.isEmpty()) {
        violations.add(new Violation(Field.HEADER_NAME, i, Reason.REQUIRED));
      } else if (!HEADER_NAME_PATTERN.matcher(name).matches()) {
        violations.add(new Violation(Field.HEADER_NAME, i, Reason.INVALID_HEADER_NAME));
      }
      if (!isHeaderValue(header.value())) {
        violations.add(new Violation(Field.HEADER_VALUE, i, Reason.INVALID_HEADER_VALUE));
      }
    }
  }

  private static void validateRanges(CustomStateCard card, List<Violation> violations) {
    if (card.timeoutSeconds() < TIMEOUT_SECONDS_MIN || card.timeoutSeconds() > TIMEOUT_SECONDS_MAX) {
      violations.add(new Violation(Field.TIMEOUT_SECONDS, Reason.OUT_OF_RANGE));
    }
    if (card.refreshSeconds() < REFRESH_SECONDS_MIN || card.refreshSeconds() > REFRESH_SECONDS_MAX) {
      violations.add(new Violation(Field.REFRESH_SECONDS, Reason.OUT_OF_RANGE));
    }
  }

  private static void validateRules(CustomStateCard card, List<Violation> violations) {
    List<Rule> rules = card.rules();
    if (rules.size() > MAX_RULES) {
      violations.add(new Violation(Field.RULES, Reason.TOO_MANY));
    }
    for (int i = 0; i < rules.size(); i++) {
      Rule rule = rules.get(i);
      validatePath(Field.RULE_PATH, i, rule.path(), violations);
      if (rule.state() == null) {
        violations.add(new Violation(Field.RULE_STATE, i, Reason.REQUIRED));
      }
      if (rule.operator() == null) {
        violations.add(new Violation(Field.RULE_OPERATOR, i, Reason.REQUIRED));
        continue;
      }
      switch (rule.operator()) {
        case MATCHES -> {
          if (rule.operand().isEmpty()) {
            violations.add(new Violation(Field.RULE_OPERAND, i, Reason.REQUIRED));
          } else if (!isRegex(rule.operand())) {
            violations.add(new Violation(Field.RULE_OPERAND, i, Reason.INVALID_REGEX));
          }
        }
        case LT, LE, GT, GE -> {
          if (rule.operand().isBlank()) {
            violations.add(new Violation(Field.RULE_OPERAND, i, Reason.REQUIRED));
          } else if (!isNumber(rule.operand())) {
            violations.add(new Violation(Field.RULE_OPERAND, i, Reason.NOT_A_NUMBER));
          }
        }
        case EQUALS, NOT_EQUALS, EXISTS, NOT_EXISTS -> {
          // any operand is valid, an empty operand compares with the empty string
        }
      }
    }
  }

  private static void validateStates(CustomStateCard card, List<Violation> violations) {
    if (card.defaultState() == null) {
      violations.add(new Violation(Field.DEFAULT_STATE, Reason.REQUIRED));
    }
    if (card.errorState() == null) {
      violations.add(new Violation(Field.ERROR_STATE, Reason.REQUIRED));
    } else if (card.errorState() == CardState.GREEN) {
      violations.add(new Violation(Field.ERROR_STATE, Reason.NOT_ALLOWED));
    }
  }

  private static boolean isUrlWithScheme(String url, Set<String> schemes) {
    try {
      URI uri = new URI(url);
      String scheme = uri.getScheme();
      String host = uri.getHost();
      return scheme != null && schemes.contains(scheme.toLowerCase(Locale.ROOT)) && host != null && !host.isEmpty();
    } catch (URISyntaxException e) {
      return false;
    }
  }

  private static boolean isHeaderValue(String value) {
    // control characters would allow injecting further header lines
    return value.chars().noneMatch(c -> c < 0x20 && c != '\t' || c == 0x7F);
  }

  private static boolean isRegex(String expression) {
    try {
      Pattern.compile(expression);
      return true;
    } catch (PatternSyntaxException e) {
      return false;
    }
  }

  private static boolean isNumber(String text) {
    try {
      new BigDecimal(text.trim());
      return true;
    } catch (NumberFormatException e) {
      return false;
    }
  }
}
