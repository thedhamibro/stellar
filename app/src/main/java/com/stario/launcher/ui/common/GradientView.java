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

package com.stario.launcher.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.stario.launcher.themes.ThemedActivity;

/**
 * Three soft blobs in the theme colors, drifting slowly over a flat background.
 */
public class GradientView extends View {
    private static final int FRAME_DELAY = 33;
    private static final float LOOP_MS = 24_000f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final RadialGradient[] blobs = new RadialGradient[3];
    private int background;

    public GradientView(@NonNull Context context) {
        super(context);

        init(context);
    }

    public GradientView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        init(context);
    }

    public GradientView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        init(context);
    }

    private void init(Context context) {
        if (!(context instanceof ThemedActivity)) {
            throw new RuntimeException("GradientView must be in a ThemedActivity.");
        }

        ThemedActivity activity = (ThemedActivity) context;
        background = activity.getAttributeData(com.google.android.material.R.attr.colorSurfaceContainer);

        int[] colors = {
                activity.getAttributeData(com.google.android.material.R.attr.colorPrimaryContainer),
                activity.getAttributeData(com.google.android.material.R.attr.colorSecondaryContainer),
                activity.getAttributeData(com.google.android.material.R.attr.colorSurfaceContainerHigh)
        };

        // Unit circles, scaled and moved with a matrix on every frame
        for (int index = 0; index < blobs.length; index++) {
            blobs[index] = new RadialGradient(0, 0, 1, colors[index],
                    ColorUtils.setAlphaComponent(colors[index], 0), Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();

        canvas.drawColor(background);

        double angle = SystemClock.uptimeMillis() % (long) LOOP_MS / LOOP_MS * 2 * Math.PI;
        float radius = Math.max(width, height) * 0.6f;

        for (int index = 0; index < blobs.length; index++) {
            // Whole number speeds, so the loop has no jump at the end
            double phase = index * 2.1;
            float x = width * (0.5f + 0.45f * (float) Math.cos(angle * (index == 1 ? -1 : 1) + phase));
            float y = height * (0.5f + 0.45f * (float) Math.sin(angle * (index == 2 ? 2 : 1) + phase));

            matrix.setScale(radius, radius);
            matrix.postTranslate(x, y);
            blobs[index].setLocalMatrix(matrix);

            paint.setShader(blobs[index]);
            canvas.drawRect(0, 0, width, height, paint);
        }

        postInvalidateDelayed(FRAME_DELAY);
    }
}
