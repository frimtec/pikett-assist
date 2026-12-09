package com.github.frimtec.android.pikettassist.service.customstate;

import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.CustomStateCard.Rule;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Evaluates the rules of a custom state card, each on the value selected by its path.
 */
public final class RuleEvaluator {

  /**
   * Longer values never match a {@code MATCHES} rule. Bounds the input of user-configured regular expressions.
   */
  public static final int REGEX_VALUE_MAX_LENGTH = 256;

  private RuleEvaluator() {
  }

  /**
   * @param rules        rules in evaluation order
   * @param valueOf      text of the value selected for a rule, empty for "no value"
   * @param defaultState state if no rule matches
   * @return the state of the first matching rule, or the default state
   */
  public static CardState evaluate(List<Rule> rules, Function<Rule, Optional<String>> valueOf, CardState defaultState) {
    for (Rule rule : rules) {
      // operator or state unknown to this app version: the rule never matches
      if (rule.operator() != null && rule.state() != null && matches(rule, valueOf.apply(rule))) {
        return rule.state();
      }
    }
    return defaultState;
  }

  private static boolean matches(Rule rule, Optional<String> value) {
    if (value.isEmpty()) {
      // "no value" is matched by NOT_EXISTS only, not by NOT_EQUALS
      return switch (rule.operator()) {
        case NOT_EXISTS -> true;
        case EXISTS, EQUALS, NOT_EQUALS, MATCHES, LT, LE, GT, GE -> false;
      };
    }
    String text = value.get();
    String operand = rule.operand();
    return switch (rule.operator()) {
      case EXISTS -> true;
      case NOT_EXISTS -> false;
      case EQUALS -> text.equalsIgnoreCase(operand);
      case NOT_EQUALS -> !text.equalsIgnoreCase(operand);
      case MATCHES -> matchesRegex(operand, text);
      case LT -> compare(text, operand).filter(result -> result < 0).isPresent();
      case LE -> compare(text, operand).filter(result -> result <= 0).isPresent();
      case GT -> compare(text, operand).filter(result -> result > 0).isPresent();
      case GE -> compare(text, operand).filter(result -> result >= 0).isPresent();
    };
  }

  private static boolean matchesRegex(String regex, String text) {
    if (text.length() > REGEX_VALUE_MAX_LENGTH) {
      return false;
    }
    try {
      return Pattern.matches(regex, text);
    } catch (PatternSyntaxException e) {
      return false;
    }
  }

  private static Optional<Integer> compare(String text, String operand) {
    try {
      return Optional.of(new BigDecimal(text.trim()).compareTo(new BigDecimal(operand.trim())));
    } catch (NumberFormatException e) {
      return Optional.empty();
    }
  }
}
