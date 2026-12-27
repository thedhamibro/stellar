/*
 * Copyright (C) 2025 Răzvan Albu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.stario.launcher.ui.common.lock;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;

import androidx.annotation.NonNull;

import com.stario.launcher.BuildConfig;
import com.stario.launcher.activities.launcher.Launcher;
import com.stario.launcher.services.AccessibilityService;
import com.stario.launcher.ui.common.grid.DynamicGridLayout;

public class LockDetector extends DynamicGridLayout {
    public static final String PREFERENCE_ENTRY = "com.stario.LockDetector.LOCK";
    public static final String LEGACY_ANIMATION = "com.stario.LockDetector.LEGACY_LOCK_ANIMATION";

    private final DoubleTapDetector detector;

    public LockDetector(Context context, AttributeSet attrs) {
        super(context, attrs);

        if (!(context instanceof Launcher)) {
            throw new RuntimeException("LockDetector needs the Launcher context. (Is this view used in an activity other than Launcher.java?)");
        }

        detector = new DoubleTapDetector(((Launcher) context));
        setHapticFeedbackEnabled(false);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();

        // the parent only gets touches that no icon or widget took, so this is empty space
        ((View) getParent()).setOnTouchListener((view, event) -> {
            detector.onTouchEvent(event);

            return false;
        });
    }

    class DoubleTapDetector extends GestureDetector.SimpleOnGestureListener {
        private final SharedPreferences preferences;
        private final GestureDetector detector;
        private final Activity activity;
        private final int touchSlop;

        private float downX;
        private float downY;
        private boolean tracking;

        private DoubleTapDetector(Launcher activity) {
            this.activity = activity;
            this.preferences = activity.getApplicationContext().getSettings();
            this.detector = new GestureDetector(activity, this);
            this.touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
        }

        public void onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();

            if (action == MotionEvent.ACTION_DOWN) {
                tracking = true;
            }

            // swipes that start on an icon reach us without their down event
            if (!tracking) {
                return;
            }

            if (action == MotionEvent.ACTION_UP ||
                    action == MotionEvent.ACTION_CANCEL) {
                tracking = false;
            }

            detector.onTouchEvent(event);
        }

        @Override
        public boolean onDoubleTapEvent(@NonNull MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP &&
                    Math.hypot(event.getX() - downX, event.getY() - downY) < touchSlop &&
                    event.getEventTime() - event.getDownTime() < ViewConfiguration.getLongPressTimeout()) {
                lock(event.getRawX(), event.getRawY());
            }

            return true;
        }

        private void lock(float x, float y) {
            if (isAccessibilitySettingsOn(activity) &&
                    preferences.getBoolean(PREFERENCE_ENTRY, false)) {

                if (!preferences.getBoolean(LEGACY_ANIMATION, false)) {
                    getClosingAnimationView()
                            .closeTo(x, y, () -> sleep(activity));
                } else {
                    sleep(activity);
                }
            }
        }

        private ClosingAnimationView getClosingAnimationView() {
            View view = LockDetector.this;

            while (view != null) {
                if (view instanceof ClosingAnimationView) {
                    return (ClosingAnimationView) view;
                }

                ViewParent parent = view.getParent();

                if (parent instanceof View) {
                    view = (View) parent;
                } else {
                    view = null;
                }
            }

            throw new RuntimeException("This view must be a child of " +
                    ClosingAnimationView.class.getName());
        }

        private void sleep(Context context) {
            AccessibilityManager manager =
                    (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
            AccessibilityEvent event = AccessibilityEvent.obtain();

            event.setEventType(AccessibilityEvent.TYPE_ANNOUNCEMENT);
            event.setClassName(getClass().getName());
            event.setAction(AccessibilityService.LOCK);

            activity.setShowWhenLocked(true);
            manager.sendAccessibilityEvent(event);
        }

        private boolean isAccessibilitySettingsOn(Context context) {
            int accessibilityEnabled = 0;

            final String service = BuildConfig.APPLICATION_ID + "/" +
                    AccessibilityService.class.getCanonicalName();
            try {
                accessibilityEnabled = android.provider.Settings.Secure.getInt(context.getContentResolver(),
                        android.provider.Settings.Secure.ACCESSIBILITY_ENABLED);
            } catch (android.provider.Settings.SettingNotFoundException exception) {
                Log.e("", "Error finding setting, default accessibility to not found: " +
                        exception.getMessage());
            }

            TextUtils.SimpleStringSplitter stringColonSplitter =
                    new TextUtils.SimpleStringSplitter(':');

            if (accessibilityEnabled == 1) {
                String settingValue = android.provider.Settings.Secure.getString(context.getContentResolver(),
                        android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);

                if (settingValue != null) {
                    stringColonSplitter.setString(settingValue);

                    while (stringColonSplitter.hasNext()) {
                        String accessibilityService = stringColonSplitter.next();
                        if (accessibilityService.equalsIgnoreCase(service)) {
                            return true;
                        }
                    }
                }
            }

            return false;
        }
    }
}
