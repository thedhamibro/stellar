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

package com.stario.launcher.activities.launcher;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.stario.launcher.R;
import com.stario.launcher.apps.UsageSeed;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.dialogs.ActionDialog;

/**
 * Explains what is read before asking for usage access
 */
class UsageDialog extends ActionDialog {
    UsageDialog(@NonNull ThemedActivity activity) {
        super(activity);
    }

    @NonNull
    @Override
    protected View inflateContent(LayoutInflater inflater) {
        View root = inflater.inflate(R.layout.pop_up_usage, null);

        root.findViewById(R.id.proceed)
                .setOnClickListener(v -> {
                    showUsageSettings();
                    dismiss();
                });
        root.findViewById(R.id.cancel)
                .setOnClickListener(v -> {
                    UsageSeed.skip(activity.getApplicationContext());
                    dismiss();
                });

        return root;
    }

    private void showUsageSettings() {
        Intent intent = new Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)
                .setData(Uri.fromParts("package", activity.getPackageName(), null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        UsageSeed.waitForAccess(activity.getApplicationContext());

        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            try {
                // not every system accepts the package, show the whole list
                activity.startActivity(intent.setData(null));
            } catch (ActivityNotFoundException ignored) {
                UsageSeed.skip(activity.getApplicationContext());
            }
        }
    }

    @Override
    protected boolean blurBehind() {
        return true;
    }

    @Override
    protected int getDesiredInitialState() {
        return BottomSheetBehavior.STATE_EXPANDED;
    }
}
