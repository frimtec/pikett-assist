package com.github.frimtec.android.pikettassist.ui.common;

import androidx.annotation.DrawableRes;

import com.github.frimtec.android.pikettassist.R;
import com.github.frimtec.android.pikettassist.domain.CardIcon;

/**
 * Drawables of the icons a custom state card can use.
 */
public final class CardIcons {

  private CardIcons() {
  }

  /**
   * @param icon icon of the card, null for an icon unknown to this app version
   */
  @DrawableRes
  public static int drawable(CardIcon icon) {
    if (icon == null) {
      return R.drawable.ic_info_24dp;
    }
    return switch (icon) {
      case GENERIC -> R.drawable.ic_info_24dp;
      case SERVER -> R.drawable.ic_card_server;
      case SERVICE -> R.drawable.ic_card_service;
      case DATABASE -> R.drawable.ic_card_database;
      case CLOUD -> R.drawable.ic_card_cloud;
      case TICKET -> R.drawable.ic_card_ticket;
      case CHART -> R.drawable.ic_card_chart;
      case WARNING -> R.drawable.ic_warning_24dp;
    };
  }
}
