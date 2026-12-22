package com.snitunnel.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

    @Test public void toggleRowUpdatesTheSwitch() {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            clickTab(activity, "Settings");
            android.widget.Switch before = switchNear(activity.getWindow().getDecorView(), "Show in the bottom bar");
            assertNotNull("toggle exists", before);
            assertTrue(before.isChecked());
            clickRow(activity, "Show in the bottom bar");
            android.widget.Switch after = switchNear(activity.getWindow().getDecorView(), "Show in the bottom bar");
            assertNotNull(after);
            assertFalse("the switch must show the saved state", after.isChecked());
        }
    }

    @Test public void connectActionReflectsTunnelState() {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            try {
                View connect = findText(activity.getWindow().getDecorView(), "Connect");
                assertNotNull("Connect action exists", connect);
                TunnelService.active = true;
                TunnelService.verified = true;
                // The status tick reposts itself every second, so advance the clock once.
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
                assertEquals("Disconnect", ((android.widget.Button) connect).getText().toString());
            } finally {
                TunnelService.active = false;
                TunnelService.verified = false;
            }
        }
    }

    @Test public void usageScreenRendersTheChart() {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity activity = controller.setup().get();
            clickTab(activity, "Usage");
            assertTrue(containsText(activity.getWindow().getDecorView(), "DAILY TRAFFIC"));
        }
    }

    private static void clickTab(MainActivity activity, String text) { clickRow(activity, text); }
    private static void clickRow(MainActivity activity, String text) {
        View view = findText(activity.getWindow().getDecorView(), text);
        assertNotNull(text + " exists", view);
        while (view != null && !view.isClickable()) view = (View) view.getParent();
        assertNotNull(text + " is clickable", view);
        view.performClick();
    }
    private static android.widget.Switch switchNear(View root, String text) {
        View view = findText(root, text);
        while (view != null && !view.isClickable()) view = (View) view.getParent();
        return view == null ? null : firstSwitch(view);
    }
    private static android.widget.Switch firstSwitch(View view) {
        if (view instanceof android.widget.Switch) return (android.widget.Switch) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int n = 0; n < group.getChildCount(); n++) {
                android.widget.Switch found = firstSwitch(group.getChildAt(n));
                if (found != null) return found;
            }
        }
        return null;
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
