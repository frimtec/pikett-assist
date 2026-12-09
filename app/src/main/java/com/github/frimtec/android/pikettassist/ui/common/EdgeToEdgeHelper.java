package com.github.frimtec.android.pikettassist.ui.common;

import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public final class EdgeToEdgeHelper {

  public static void handleInsets(View rootView) {
    handleInsets(rootView, false);
  }

  /**
   * @param withKeyboard true for screens with input fields: the content also makes room for the on-screen keyboard
   */
  public static void handleInsets(View rootView, boolean withKeyboard) {
    int types = WindowInsetsCompat.Type.systemBars() |
        WindowInsetsCompat.Type.displayCutout() |
        (withKeyboard ? WindowInsetsCompat.Type.ime() : 0);
    ViewCompat.setOnApplyWindowInsetsListener(
        rootView,
        (view, windowInsets) -> {
          Insets insets = windowInsets.getInsets(types);
          view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
          return WindowInsetsCompat.CONSUMED;
        }
    );

  }
}
