package com.victor.mascota;

import android.view.MotionEvent;
import android.view.View;

final class PressAction {
    static void bind(View button, Runnable action) {
        // Keep keyboard and accessibility activation on the normal click path.
        button.setOnClickListener(v -> action.run());
        button.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && v.isEnabled()) {
                v.performClick();
            }
            // Consume release too, even if the button now has another action.
            return true;
        });
    }
}
