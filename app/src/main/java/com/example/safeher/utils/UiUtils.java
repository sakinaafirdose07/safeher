package com.example.safeher.utils;

import android.app.Activity;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Shared UI helpers for edge-to-edge system bar insets and Firebase configuration banner visibility.
 */
public final class UiUtils {

    private UiUtils() {
    }

    public static void setupEdgeToEdge(AppCompatActivity activity, View root) {
        EdgeToEdge.enable(activity);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }
    }

    public static void updateFirebaseBanner(Activity activity, View bannerView) {
        if (bannerView == null || activity == null) {
            return;
        }
        bannerView.setVisibility(FirebaseConfig.isFirebaseConfigured(activity) ? View.GONE : View.VISIBLE);
    }
}
