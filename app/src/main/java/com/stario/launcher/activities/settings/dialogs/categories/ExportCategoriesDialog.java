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

package com.stario.launcher.activities.settings.dialogs.categories;

import android.content.Intent;
import android.content.res.Configuration;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.stario.launcher.R;
import com.stario.launcher.apps.CategoryTransfer;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.dialogs.ActionDialog;

/**
 * Lets the user pick what goes to the AI chat besides the app list
 */
public class ExportCategoriesDialog extends ActionDialog {
    public ExportCategoriesDialog(@NonNull ThemedActivity activity) {
        super(activity);
    }

    @NonNull
    @Override
    protected View inflateContent(LayoutInflater inflater) {
        View root = inflater.inflate(R.layout.pop_up_export_categories, null);

        MaterialSwitch sizes = root.findViewById(R.id.sizes);
        MaterialSwitch columns = root.findViewById(R.id.columns);
        MaterialSwitch usage = root.findViewById(R.id.usage);
        MaterialSwitch hidden = root.findViewById(R.id.hidden);
        MaterialSwitch screen = root.findViewById(R.id.screen);

        // columns are no use without the sizes
        columns.setEnabled(false);
        sizes.setOnCheckedChangeListener((button, checked) -> {
            columns.setEnabled(checked);

            if (!checked) {
                columns.setChecked(false);
            }
        });

        root.findViewById(R.id.cancel)
                .setOnClickListener(view -> dismiss());
        root.findViewById(R.id.proceed)
                .setOnClickListener(view -> {
                    share(sizes.isChecked(), columns.isChecked(), usage.isChecked(),
                            hidden.isChecked(), screen.isChecked());
                    dismiss();
                });

        return root;
    }

    // the upright way round, whichever way the phone is held now
    private String getScreenSize() {
        Configuration configuration = activity.getResources().getConfiguration();
        int width = configuration.screenWidthDp;
        int height = configuration.screenHeightDp;

        return Math.min(width, height) + " x " + Math.max(width, height);
    }

    private void share(boolean sizes, boolean columns, boolean usage,
                       boolean hidden, boolean screen) {
        CategoryTransfer.save(activity.getApplicationContext(), CategoryTransfer.AT_EXPORT);

        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, CategoryTransfer.export(
                sizes ? activity.getApplicationContext() : null, columns,
                usage ? activity.getApplicationContext()
                        .getSharedPreferences(Entry.APP_LAUNCHES) : null,
                hidden, screen ? getScreenSize() : null));

        activity.startActivity(Intent.createChooser(intent, null));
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
