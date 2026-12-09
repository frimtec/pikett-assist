package com.github.frimtec.android.pikettassist.ui.settings;

import androidx.annotation.StringRes;

import com.github.frimtec.android.pikettassist.R;
import com.github.frimtec.android.pikettassist.domain.CardIcon;
import com.github.frimtec.android.pikettassist.domain.CardState;
import com.github.frimtec.android.pikettassist.domain.RuleOperator;
import com.github.frimtec.android.pikettassist.service.customstate.CustomStateCardValidator.Reason;

/**
 * String resources for the values shown in the custom state card editor.
 */
final class CustomStateCardLabels {

  private CustomStateCardLabels() {
  }

  @StringRes
  static int state(CardState state) {
    return switch (state) {
      case OFF -> R.string.custom_state_card_state_off;
      case GREEN -> R.string.custom_state_card_state_green;
      case YELLOW -> R.string.custom_state_card_state_yellow;
      case RED -> R.string.custom_state_card_state_red;
    };
  }

  @StringRes
  static int icon(CardIcon icon) {
    return switch (icon) {
      case GENERIC -> R.string.custom_state_card_icon_generic;
      case SERVER -> R.string.custom_state_card_icon_server;
      case SERVICE -> R.string.custom_state_card_icon_service;
      case DATABASE -> R.string.custom_state_card_icon_database;
      case CLOUD -> R.string.custom_state_card_icon_cloud;
      case TICKET -> R.string.custom_state_card_icon_ticket;
      case CHART -> R.string.custom_state_card_icon_chart;
      case WARNING -> R.string.custom_state_card_icon_warning;
    };
  }

  @StringRes
  static int operator(RuleOperator operator) {
    return switch (operator) {
      case EQUALS -> R.string.custom_state_card_operator_equals;
      case NOT_EQUALS -> R.string.custom_state_card_operator_not_equals;
      case MATCHES -> R.string.custom_state_card_operator_matches;
      case LT -> R.string.custom_state_card_operator_lt;
      case LE -> R.string.custom_state_card_operator_le;
      case GT -> R.string.custom_state_card_operator_gt;
      case GE -> R.string.custom_state_card_operator_ge;
      case EXISTS -> R.string.custom_state_card_operator_exists;
      case NOT_EXISTS -> R.string.custom_state_card_operator_not_exists;
    };
  }

  /**
   * The text of {@link Reason#OUT_OF_RANGE} takes the limits of the range as format arguments.
   */
  @StringRes
  static int reason(Reason reason) {
    return switch (reason) {
      case REQUIRED -> R.string.custom_state_card_error_required;
      case TOO_LONG -> R.string.custom_state_card_error_too_long;
      case TOO_MANY -> R.string.custom_state_card_error_too_many;
      case OUT_OF_RANGE -> R.string.custom_state_card_error_out_of_range;
      case NOT_HTTPS_URL -> R.string.custom_state_card_error_not_https_url;
      case NOT_WEB_URL -> R.string.custom_state_card_error_not_web_url;
      case INVALID_HEADER_NAME -> R.string.custom_state_card_error_invalid_header_name;
      case INVALID_HEADER_VALUE -> R.string.custom_state_card_error_invalid_header_value;
      case INVALID_PATH -> R.string.custom_state_card_error_invalid_path;
      case INVALID_REGEX -> R.string.custom_state_card_error_invalid_regex;
      case NOT_A_NUMBER -> R.string.custom_state_card_error_not_a_number;
      case NOT_ALLOWED -> R.string.custom_state_card_error_not_allowed;
    };
  }
}
