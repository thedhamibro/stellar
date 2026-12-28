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

import android.content.ClipData;
import android.content.ClipboardManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.stario.launcher.R;
import com.stario.launcher.apps.CategoryTransfer;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.dialogs.ActionDialog;
import com.stario.launcher.ui.utils.UiUtils;

import org.json.JSONException;

/**
 * Takes the answer of an AI chat, shows what it would change and applies it once confirmed.
 */
public class ImportCategoriesDialog extends ActionDialog {
    private CategoryTransfer.Plan plan;
    private boolean finished;

    private TextView proceed;
    private TextView summary;
    private TextView details;
    private EditText answer;
    private View cancel;
    private View paste;
    private View undoImport;
    private View restoreExport;

    public ImportCategoriesDialog(@NonNull ThemedActivity activity) {
        super(activity);
    }

    @NonNull
    @Override
    protected View inflateContent(LayoutInflater inflater) {
        View root = inflater.inflate(R.layout.pop_up_import_categories, null);

        answer = root.findViewById(R.id.answer);
        summary = root.findViewById(R.id.summary);
        details = root.findViewById(R.id.details);
        proceed = root.findViewById(R.id.proceed);
        cancel = root.findViewById(R.id.cancel);
        paste = root.findViewById(R.id.paste);
        undoImport = root.findViewById(R.id.undo_import);
        restoreExport = root.findViewById(R.id.restore_export);

        undoImport.setOnClickListener(view -> restore(CategoryTransfer.BEFORE_IMPORT));
        restoreExport.setOnClickListener(view -> restore(CategoryTransfer.AT_EXPORT));

        answer.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable content) {
                reset();
            }
        });

        paste.setOnClickListener(view -> paste());
        cancel.setOnClickListener(view -> dismiss());
        proceed.setOnClickListener(view -> {
            if (finished) {
                dismiss();
            } else if (plan == null) {
                review();
            } else {
                apply();
            }
        });

        return root;
    }

    @Override
    public void show() {
        super.show();

        if (finished) {
            answer.setText("");
        }

        // apps might have changed while the dialog was closed
        reset();
    }

    private void reset() {
        plan = null;
        finished = false;

        setBusy(false);
        cancel.setVisibility(View.VISIBLE);
        proceed.setText(R.string.review_button);
        summary.setText(R.string.import_categories_description);
        details.setVisibility(View.GONE);
        updateRestoreButtons();
    }

    private void updateRestoreButtons() {
        undoImport.setVisibility(CategoryTransfer.isSaved(activity.getApplicationContext(),
                CategoryTransfer.BEFORE_IMPORT) ? View.VISIBLE : View.GONE);
        restoreExport.setVisibility(CategoryTransfer.isSaved(activity.getApplicationContext(),
                CategoryTransfer.AT_EXPORT) ? View.VISIBLE : View.GONE);
    }

    private void restore(String slot) {
        setBusy(true);

        try {
            CategoryTransfer.restore(activity.getApplicationContext(), slot, () -> {
                setBusy(false);
                showEnd(activity.getString(R.string.layout_restored));
            });
        } catch (JSONException | IllegalArgumentException exception) {
            Log.e("ImportCategoriesDialog", "restore", exception);
            setBusy(false);
            summary.setText(R.string.layout_restore_failed);
        }
    }

    private void paste() {
        ClipboardManager clipboard = activity.getSystemService(ClipboardManager.class);
        ClipData clip = clipboard.getPrimaryClip();

        if (clip != null && clip.getItemCount() > 0) {
            answer.setText(clip.getItemAt(0).coerceToText(activity));
        }
    }

    private void review() {
        UiUtils.hideKeyboard(answer);

        try {
            plan = CategoryTransfer.read(activity.getApplicationContext(),
                    answer.getText().toString());
        } catch (JSONException exception) {
            Log.e("ImportCategoriesDialog", "review", exception);
            summary.setText(R.string.import_categories_invalid);

            return;
        }

        if (plan.moves.isEmpty() && plan.resizes.isEmpty() && plan.getColumns() == 0 &&
                !plan.changesOrder()) {
            finish(R.string.import_categories_nothing);

            return;
        }

        summary.setText(describe(R.string.import_categories_review));
        proceed.setText(R.string.apply_button);

        StringBuilder moves = new StringBuilder();
        for (CategoryTransfer.Move move : plan.moves) {
            if (moves.length() > 0) {
                moves.append('\n');
            }

            moves.append(activity.getString(R.string.import_categories_move,
                    move.getLabel(), move.getOldCategory(), move.getNewCategory()));
        }

        for (CategoryTransfer.Resize resize : plan.resizes) {
            if (moves.length() > 0) {
                moves.append('\n');
            }

            moves.append(activity.getString(R.string.import_categories_resize,
                    resize.getFolder(), resize.getOldSize(), resize.getNewSize()));
        }

        details.setText(moves);
        details.setVisibility(View.VISIBLE);
    }

    private void apply() {
        setBusy(true);

        CategoryTransfer.apply(activity.getApplicationContext(), plan, () -> {
            setBusy(false);
            finish(R.string.import_categories_done);
        });
    }

    private void finish(int title) {
        showEnd(describe(title));
    }

    private void showEnd(String message) {
        finished = true;

        summary.setText(message);
        updateRestoreButtons();
        details.setVisibility(View.GONE);
        cancel.setVisibility(View.GONE);
        proceed.setText(R.string.done);
    }

    private void setBusy(boolean busy) {
        proceed.setEnabled(!busy);
        answer.setEnabled(!busy);
        cancel.setEnabled(!busy);
        paste.setEnabled(!busy);
        undoImport.setEnabled(!busy);
        restoreExport.setEnabled(!busy);
    }

    private String describe(int title) {
        StringBuilder text = new StringBuilder(activity.getString(title, plan.moves.size()));

        if (!plan.newCategories.isEmpty()) {
            text.append('\n').append(activity.getString(R.string.import_categories_new,
                    plan.newCategories.size(), String.join(", ", plan.newCategories)));
        }

        appendCount(text, R.string.import_categories_resized, plan.resizes.size());

        if (plan.getColumns() != 0) {
            text.append('\n').append(activity.getString(R.string.import_categories_columns,
                    plan.getOldColumns(), plan.getColumns()));
        }

        if (plan.changesOrder()) {
            text.append('\n').append(activity.getString(R.string.import_categories_order));
        }
        appendCount(text, R.string.import_categories_unchanged, plan.getUnchanged());
        appendCount(text, R.string.import_categories_unanswered, plan.getUnanswered());
        appendCount(text, R.string.import_categories_skipped, plan.getSkipped());

        return text.toString();
    }

    private void appendCount(StringBuilder text, int resource, int count) {
        if (count > 0) {
            text.append('\n').append(activity.getString(resource, count));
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
