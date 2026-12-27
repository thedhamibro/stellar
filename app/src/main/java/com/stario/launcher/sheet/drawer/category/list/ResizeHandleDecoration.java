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

package com.stario.launcher.sheet.drawer.category.list;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.R;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.Measurements;

import java.util.function.Supplier;

/**
 * Draws an outline with a handle in both bottom corners of the selected folder. While it is
 * resized, the outline takes the new size and shows it. The folder itself does not change.
 */
final class ResizeHandleDecoration extends RecyclerView.ItemDecoration {
    static final int HANDLE_NONE = 0;
    static final int HANDLE_LEFT = 1;
    static final int HANDLE_RIGHT = 2;

    private static final int HANDLE_STROKE_WIDTH_DP = 6;
    private static final int STROKE_WIDTH_DP = 2;
    // same as the padding and the background corners in the folder layout
    private static final int TILE_PADDING_DP = 5;
    private static final int CORNER_RADIUS_DP = 30;
    // how far from the corner a handle can be touched
    private static final int TOUCH_INSIDE_DP = 32;
    private static final int TOUCH_OUTSIDE_DP = 10;

    private static final int LABEL_TEXT_SIZE_SP = 20;
    private static final int LABEL_PADDING_DP = 10;
    private static final int ARC_START = 20;
    private static final int ARC_SWEEP = 50;

    private final FolderGridLayoutManager manager;
    private final Supplier<View> selectedTile;
    private final ThemedActivity activity;
    private final Paint labelBackground;
    private final Paint borderPaint;
    private final Paint handlePaint;
    private final Paint labelPaint;
    private final RectF outline;
    private final RectF scratch;

    private GridResize resize;

    /**
     * @param selectedTile Provides the tile that shows the handles, or {@code null} to hide them
     */
    ResizeHandleDecoration(@NonNull ThemedActivity activity, @NonNull FolderGridLayoutManager manager,
                           @NonNull Supplier<View> selectedTile) {
        this.activity = activity;
        this.manager = manager;
        this.selectedTile = selectedTile;
        this.outline = new RectF();
        this.scratch = new RectF();

        int color = activity.getAttributeData(androidx.appcompat.R.attr.colorPrimary);

        borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setColor(color);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Measurements.dpToPx(STROKE_WIDTH_DP));

        handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        handlePaint.setColor(color);
        handlePaint.setStyle(Paint.Style.STROKE);
        handlePaint.setStrokeCap(Paint.Cap.ROUND);
        handlePaint.setStrokeWidth(Measurements.dpToPx(HANDLE_STROKE_WIDTH_DP));

        labelBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelBackground.setColor(activity.getAttributeData(
                com.google.android.material.R.attr.colorPrimaryContainer));

        labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setColor(activity.getAttributeData(
                com.google.android.material.R.attr.colorOnPrimaryContainer));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(ResourcesCompat.getFont(activity, R.font.dm_sans_medium));
        labelPaint.setTextSize(Measurements.spToPx(LABEL_TEXT_SIZE_SP));
    }

    /**
     * @param resize The resize to preview, or {@code null} to go back to the size of the tile
     */
    void setResize(@Nullable GridResize resize) {
        this.resize = resize;
    }

    /**
     * @return The handle of the tile at a point inside the recycler
     */
    static int findHandle(@NonNull View tile, float x, float y) {
        int padding = Measurements.dpToPx(TILE_PADDING_DP);
        int inside = Measurements.dpToPx(TOUCH_INSIDE_DP);
        int outside = Measurements.dpToPx(TOUCH_OUTSIDE_DP);

        float left = tile.getX() + padding;
        float right = tile.getX() + tile.getWidth() - padding;
        float bottom = tile.getY() + tile.getHeight() - padding;

        if (y < bottom - inside || y > bottom + outside) {
            return HANDLE_NONE;
        }

        if (x >= right - inside && x <= right + outside) {
            return HANDLE_RIGHT;
        }

        if (x >= left - outside && x <= left + inside) {
            return HANDLE_LEFT;
        }

        return HANDLE_NONE;
    }

    @Override
    public void onDrawOver(@NonNull Canvas canvas, @NonNull RecyclerView parent,
                           @NonNull RecyclerView.State state) {
        View tile = selectedTile.get();

        if (tile == null) {
            return;
        }

        float left = tile.getX();
        float top = tile.getY();
        float right = left + tile.getWidth();
        float bottom = top + tile.getHeight();

        if (resize != null) {
            int cellSize = manager.getCellSize();

            bottom = top + resize.getHeight() * cellSize;

            if (resize.fromLeft) {
                left = right - resize.getWidth() * cellSize;
            } else {
                right = left + resize.getWidth() * cellSize;
            }
        }

        outline.set(left, top, right, bottom);

        int padding = Measurements.dpToPx(TILE_PADDING_DP);
        outline.inset(padding, padding);

        int radius = Measurements.dpToPx(CORNER_RADIUS_DP);
        canvas.drawRoundRect(outline, radius, radius, borderPaint);

        // angles go clockwise from the right side
        scratch.set(outline.right - 2 * radius, outline.bottom - 2 * radius,
                outline.right, outline.bottom);
        canvas.drawArc(scratch, ARC_START, ARC_SWEEP, false, handlePaint);

        scratch.set(outline.left, outline.bottom - 2 * radius,
                outline.left + 2 * radius, outline.bottom);
        canvas.drawArc(scratch, 180 - ARC_START - ARC_SWEEP, ARC_SWEEP, false, handlePaint);

        if (resize != null) {
            drawLabel(canvas, activity.getString(R.string.folder_size,
                    resize.getWidth(), resize.getHeight()));
        }
    }

    private void drawLabel(@NonNull Canvas canvas, @NonNull String text) {
        int padding = Measurements.dpToPx(LABEL_PADDING_DP);
        float width = labelPaint.measureText(text) + 2 * padding;
        float height = labelPaint.descent() - labelPaint.ascent() + padding;

        scratch.set(outline.centerX() - width / 2, outline.centerY() - height / 2,
                outline.centerX() + width / 2, outline.centerY() + height / 2);

        canvas.drawRoundRect(scratch, height / 2, height / 2, labelBackground);
        canvas.drawText(text, scratch.centerX(),
                scratch.centerY() - (labelPaint.ascent() + labelPaint.descent()) / 2, labelPaint);
    }
}
