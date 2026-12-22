package com.snitunnel.app;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/** Real launch smoke test: the activity must build its first screen without crashing. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LaunchTest {
    @Test public void activityLaunchesAndRendersConnectionScreen() {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            assertNotNull(activity.findViewById(android.R.id.content));
            assertTrue(containsText(activity.getWindow().getDecorView(), "Connection"));
        }
    }

    @Test public void essentialsScreenOpens() {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            View settingsTab = findText(activity.getWindow().getDecorView(), "Settings");
            assertNotNull("Settings tab exists", settingsTab);
            View clickable = settingsTab;
            while (clickable != null && !clickable.isClickable()) clickable = (View) clickable.getParent();
            assertNotNull("Settings tab is clickable", clickable);
            clickable.performClick();
            assertTrue(containsText(activity.getWindow().getDecorView(), "THIS DEVICE ID"));
        }
    }

    private static boolean containsText(View view, String text) {
        return findText(view, text) != null;
    }
    private static View findText(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int n = 0; n < group.getChildCount(); n++) {
                View found = findText(group.getChildAt(n), text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
