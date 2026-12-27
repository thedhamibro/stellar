/*
 * Copyright (C) 2026 thedhamibro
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

package com.stario.launcher.apps;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.ResolveInfo;
import android.os.Process;
import android.os.UserHandle;

import com.stario.launcher.Stario;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.utils.Utils;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Fills the launch counts from Android's usage history, once, if the user agrees.
 * After that only opens from the launcher are counted.
 */
public final class UsageSeed {
    private static final String STATE = "com.stario.USAGE_SEED";
    private static final int WAITING = 1;
    private static final int DONE = 2;

    private UsageSeed() {
    }

    /**
     * @return True on a fresh install that has not answered yet
     */
    public static boolean shouldAsk(Stario stario) {
        return !stario.getSettings().contains(STATE) &&
                stario.getSharedPreferences(Entry.APP_LAUNCHES).getAll().isEmpty();
    }

    /**
     * The user was sent to the usage access settings
     */
    public static void waitForAccess(Stario stario) {
        stario.getSettings().edit().putInt(STATE, WAITING).apply();
    }

    public static void skip(Stario stario) {
        stario.getSettings().edit().putInt(STATE, DONE).apply();
    }

    /**
     * To be called when the user is back. Coming back without granting access counts as a no.
     *
     * @param onFilled runs on the UI thread if any counts were written
     */
    public static void finish(Stario stario, Runnable onFilled) {
        SharedPreferences settings = stario.getSettings();

        if (settings.getInt(STATE, 0) != WAITING) {
            return;
        }

        skip(stario);

        if (hasAccess(stario)) {
            Utils.submitTask(() -> {
                if (fill(stario)) {
                    UiUtils.post(onFilled);
                }
            });
        }
    }

    private static boolean hasAccess(Context context) {
        AppOpsManager manager = context.getSystemService(AppOpsManager.class);

        //noinspection deprecation
        return manager.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), context.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    private static boolean fill(Stario stario) {
        long now = System.currentTimeMillis();

        // Android only keeps single events for a few days, so this is as far as it goes
        UsageEvents events = stario.getSystemService(UsageStatsManager.class)
                .queryEvents(now - TimeUnit.DAYS.toMillis(30), now);

        Map<String, Integer> opens = new HashMap<>();
        UsageEvents.Event event = new UsageEvents.Event();
        String foreground = null;

        while (events.getNextEvent(event)) {
            // moving between screens of one app is not another open
            if (event.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED &&
                    !event.getPackageName().equals(foreground)) {
                foreground = event.getPackageName();
                opens.merge(foreground, 1, Integer::sum);
            }
        }

        opens.remove(stario.getPackageName());

        // a launcher is opened every time you go home, it would always be on top
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo info : stario.getPackageManager().queryIntentActivities(home, 0)) {
            // Settings has a fallback home screen with a negative priority
            if (info.priority >= 0) {
                opens.remove(info.activityInfo.packageName);
            }
        }

        UserHandle handle = Process.myUserHandle();
        SharedPreferences launches = stario.getSharedPreferences(Entry.APP_LAUNCHES);
        SharedPreferences.Editor editor = launches.edit();
        boolean filled = false;

        for (LauncherActivityInfo info : stario.getSystemService(LauncherApps.class)
                .getActivityList(null, handle)) {
            String packageName = info.getApplicationInfo().packageName;
            Integer count = opens.get(packageName);

            if (count != null) {
                String key = LauncherApplication.getLaunchKey(packageName, handle);

                editor.putInt(key, Math.max(count, launches.getInt(key, 0)));
                filled = true;
            }
        }

        editor.apply();

        return filled;
    }
}
