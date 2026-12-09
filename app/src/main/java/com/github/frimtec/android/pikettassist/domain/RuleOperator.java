package com.github.frimtec.android.pikettassist.domain;

/**
 * Operators of a custom state card rule.
 */
public enum RuleOperator {
  EQUALS(true, false),
  NOT_EQUALS(true, false),
  MATCHES(true, false),
  LT(true, true),
  LE(true, true),
  GT(true, true),
  GE(true, true),
  EXISTS(false, false),
  NOT_EXISTS(false, false);

  private final boolean operandUsed;
  private final boolean numeric;

  RuleOperator(boolean operandUsed, boolean numeric) {
    this.operandUsed = operandUsed;
    this.numeric = numeric;
  }

  /**
   * @return true if the rule operand is evaluated, false if it is ignored
   */
  public boolean isOperandUsed() {
    return operandUsed;
  }

  /**
   * @return true if value and operand are compared as decimal numbers
   */
  public boolean isNumeric() {
    return numeric;
  }
}
