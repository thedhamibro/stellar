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

package com.stario.launcher.ui.common.scrollers;

import android.content.Context;
import android.os.Build;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.PreEventNestedScrollView;

import com.stario.launcher.ui.Measurements;
import com.stario.launcher.utils.Utils;

public class BottomNestedScrollView extends PreEventNestedScrollView {
    private static final int SWIPE_DOWN_DP = 80;

    private boolean nestedScrolling;
    private Runnable swipeDownListener;
    private boolean swipeFromTop;
    private float downX;
    private float downY;

    public BottomNestedScrollView(@NonNull Context context) {
        super(context);

        init();
    }

    public BottomNestedScrollView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        init();
    }

    public BottomNestedScrollView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        init();
    }

    private void init() {
        setRotation(180);

        this.nestedScrolling = false;
    }

    /**
     * Called on a downward swipe that starts with nothing left to scroll above
     */
    public void setOnSwipeDownListener(@Nullable Runnable listener) {
        this.swipeDownListener = listener;
    }

    // only observes the gesture, scrolling and clicks behave as before
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean handled = super.dispatchTouchEvent(event);

        // raw coordinates, this view is rotated
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                swipeFromTop = !canScrollVertically(-1);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                swipeFromTop = false;
                break;
            case MotionEvent.ACTION_UP:
                float distance = event.getRawY() - downY;

                if (swipeDownListener != null && swipeFromTop &&
                        distance > Measurements.dpToPx(SWIPE_DOWN_DP) &&
                        distance > Math.abs(event.getRawX() - downX)) {
                    post(swipeDownListener);
                }
                break;
        }

        return handled;
    }

    @Override
    public void setPadding(int left, int top, int right, int bottom) {
        super.setPadding(left, bottom, right, top);
    }

    @Override
    public int getPaddingBottom() {
        return super.getPaddingTop();
    }

    @Override
    public int getPaddingTop() {
        return super.getPaddingBottom();
    }

    @Override
    public void addView(View child, int index, ViewGroup.LayoutParams params) {
        child.setRotation(child.getRotation() + 180);

        super.addView(child, index, params);
    }

    @Override
    public void onNestedScroll(@NonNull View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed) {
        super.onNestedScroll(target, dxConsumed, -dyConsumed, dxUnconsumed, -dyUnconsumed);
    }

    @Override
    public void onNestedPreScroll(@NonNull View target, int dx, int dy, @NonNull int[] consumed) {
        nestedScrolling = true;

        super.onNestedPreScroll(target, dx, dy, consumed);
    }

    @Override
    public boolean dispatchNestedPreScroll(int dx, int dy, @Nullable int[] consumed, @Nullable int[] offsetInWindow, int type) {
        boolean result;

        if (!nestedScrolling) {
            result = super.dispatchNestedPreScroll(dx, -dy, consumed, offsetInWindow, type);

            if (consumed != null) {
                consumed[1] = -consumed[1];
            }

            if (offsetInWindow != null) {
                offsetInWindow[1] = -offsetInWindow[1];
            }
        } else {
            result = super.dispatchNestedPreScroll(dx, dy, consumed, offsetInWindow, type);
        }

        nestedScrolling = false;

        return result;
    }

    @Override
    public boolean canScrollVertically(int direction) {
        return super.canScrollVertically(-direction);
    }
}
