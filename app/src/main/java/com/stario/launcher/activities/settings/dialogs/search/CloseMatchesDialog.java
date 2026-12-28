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

package com.stario.launcher.activities.settings.dialogs.search;

import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.stario.launcher.R;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.dialogs.ActionDialog;

/**
 * Warns before close matches are allowed to open on their own
 */
public class CloseMatchesDialog extends ActionDialog {
    private final Runnable onConfirm;

    public CloseMatchesDialog(@NonNull ThemedActivity activity, @NonNull Runnable onConfirm) {
        super(activity);

        this.onConfirm = onConfirm;
    }

    @NonNull
    @Override
    protected View inflateContent(LayoutInflater inflater) {
        View root = inflater.inflate(R.layout.pop_up_close_matches, null);

        root.findViewById(R.id.proceed)
                .setOnClickListener(v -> {
                    onConfirm.run();
                    dismiss();
                });
        root.findViewById(R.id.cancel)
                .setOnClickListener(v -> dismiss());

        return root;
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
