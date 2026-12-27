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

import android.content.pm.ActivityInfo;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.R;
import com.stario.launcher.apps.FolderSizes;
import com.stario.launcher.preferences.Vibrations;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.popup.PopupMenu;

/**
 * Edit mode of the folder grid. A long press selects a folder, which can then be dragged
 * or resized with its size button and its corners. While editing, taps select folders instead
 * of opening them.
 */
final class FolderEditController {
    private static final long DROP_DELAY = 150;
    private static final int MAX_AUTOSCROLL = 100;
    private static final int[][] PRESETS = {
            {1, 1}, {2, 1}, {1, 2}, {2, 2}, {3, 2}, {3, 3}, {4, 2}, {4, 4}
    };

    private final ResizeHandleDecoration resizeHandles;
    private final FolderGridLayoutManager manager;
    private final ItemTouchHelper itemTouchHelper;
    private final FolderListAdapter adapter;
    private final RecyclerView recyclerView;
    private final ThemedActivity activity;
    private final Runnable dropRunnable;

    private RecyclerView.ViewHolder dragged;
    private boolean longPressed;
    private int pendingTarget;
    private GridResize resize;

    /**
     * The layout manager and the adapter have to be already set.
     */
    FolderEditController(@NonNull ThemedActivity activity, @NonNull RecyclerView recyclerView,
                         @NonNull FolderGridLayoutManager manager,
                         @NonNull FolderListAdapter adapter) {
        this.activity = activity;
        this.recyclerView = recyclerView;
        this.manager = manager;
        this.adapter = adapter;
        this.pendingTarget = RecyclerView.NO_POSITION;
        this.dropRunnable = this::moveToPendingTarget;
        this.itemTouchHelper = new ItemTouchHelper(new DragCallback());
        this.resizeHandles = new ResizeHandleDecoration(activity, manager, this::getResizableTile);

        recyclerView.addItemDecoration(resizeHandles);

        // The handles go first and take the whole touch, so the others never see it.
        recyclerView.addOnItemTouchListener(new ResizeListener());

        // The helper goes before the last listener. It takes the touches while dragging and lets go
        // of them when the finger is lifted, which is then handled by the listener below.
        itemTouchHelper.attachToRecyclerView(recyclerView);
        recyclerView.addOnItemTouchListener(new TouchListener());
    }

    /**
     * @return {@code true} if a folder was being edited
     */
    boolean onBackPressed() {
        if (!adapter.isEditing()) {
            return false;
        }

        if (dragged == null) {
            stop();
        }

        return true;
    }

    void stop() {
        cancelResize();
        cancelMove();
        adapter.clearSelection();

        RecyclerView.ItemAnimator animator = recyclerView.getItemAnimator();

        if (animator != null) {
            animator.isRunning(() -> {
                // might be editing again by the time the animations end
                if (!adapter.isEditing()) {
                    recyclerView.setItemAnimator(null);
                }
            });
        }
    }

    private boolean select(@NonNull RecyclerView.ViewHolder holder) {
        if (!adapter.select(holder)) {
            return false;
        }

        if (recyclerView.getItemAnimator() == null) {
            DefaultItemAnimator animator = new DefaultItemAnimator();
            animator.setSupportsChangeAnimations(false);

            recyclerView.setItemAnimator(animator);
        }

        return true;
    }

    private void showSizes(@NonNull View button) {
        FolderSizes.Size current = adapter.getSelectedSize();

        if (current == null) {
            return;
        }

        PopupMenu menu = new PopupMenu(activity);

        for (int[] preset : PRESETS) {
            if (preset[0] > manager.getColumnCount()) {
                continue;
            }

            FolderSizes.Size size = new FolderSizes.Size(preset[0], preset[1]);
            boolean isCurrent = size.width == current.width && size.height == current.height;

            menu.add(new PopupMenu.Item(
                    activity.getString(R.string.folder_size, size.width, size.height),
                    isCurrent ? getCheckIcon() : null,
                    view -> resize(size)));
        }

        menu.show(activity, button, PopupMenu.PIVOT_DEFAULT);
    }

    @Nullable
    private Drawable getCheckIcon() {
        Drawable icon = AppCompatResources.getDrawable(activity, R.drawable.ic_check);

        if (icon != null) {
            icon = icon.mutate();
            icon.setTint(activity.getAttributeData(
                    com.google.android.material.R.attr.colorOnSurface));
        }

        return icon;
    }

    private void resize(@NonNull FolderSizes.Size size) {
        int position = adapter.resizeSelected(size);

        if (position != RecyclerView.NO_POSITION) {
            manager.onTileResized(position);
            recyclerView.invalidate();
        }
    }

    // the handles are hidden while the folder is moved around
    @Nullable
    private View getResizableTile() {
        FolderListAdapter.ViewHolder holder = dragged == null ? adapter.getSelectedHolder() : null;

        return holder != null ? holder.itemView : null;
    }

    private void startResize(@NonNull View tile, boolean fromLeft) {
        setResize(manager.startResize(tile, fromLeft));

        Vibrations.getInstance().vibrate();

        // cells change their size when rotating
        activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
    }

    private void finishResize() {
        GridResize finished = resize;

        cancelResize();

        if (finished != null && finished.isChanged()) {
            resize(new FolderSizes.Size(finished.getWidth(), finished.getHeight()));
        }
    }

    /**
     * Drops a resize that is still in progress, the folder keeps its size.
     */
    void cancelResize() {
        if (resize != null) {
            setResize(null);

            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }
    }

    private void setResize(@Nullable GridResize resize) {
        this.resize = resize;

        resizeHandles.setResize(resize);
        recyclerView.invalidate();
    }

    // Waits a bit before moving, or folders would jump around while passing over them.
    private void updateTarget(@NonNull RecyclerView.ViewHolder holder,
                              float translationX, float translationY) {
        int position = holder.getBindingAdapterPosition();

        if (position == RecyclerView.NO_POSITION) {
            cancelMove();

            return;
        }

        int target = manager.findTarget(position, adapter.getFirstMovable(),
                holder.itemView, translationX, translationY);

        if (target == position) {
            cancelMove();
        } else if (target != pendingTarget) {
            cancelMove();

            pendingTarget = target;
            recyclerView.postDelayed(dropRunnable, DROP_DELAY);
        }
    }

    private void moveToPendingTarget() {
        int target = pendingTarget;
        pendingTarget = RecyclerView.NO_POSITION;

        if (dragged != null && adapter.move(dragged, target)) {
            Vibrations.getInstance().vibrate();
        }
    }

    private void cancelMove() {
        recyclerView.removeCallbacks(dropRunnable);
        pendingTarget = RecyclerView.NO_POSITION;
    }

    private class ResizeListener extends RecyclerView.SimpleOnItemTouchListener {
        private int pointerId;
        private float startX;
        private float startY;

        @Override
        public boolean onInterceptTouchEvent(@NonNull RecyclerView recyclerView,
                                             @NonNull MotionEvent event) {
            if (event.getActionMasked() != MotionEvent.ACTION_DOWN) {
                return false;
            }

            // in case the end of the last touch was never received
            cancelResize();

            FolderListAdapter.ViewHolder holder = adapter.getSelectedHolder();

            if (holder == null || dragged != null
                    || holder.getTouchedSizeButton(event) != null) {
                return false;
            }

            int handle = ResizeHandleDecoration.findHandle(holder.itemView,
                    event.getX(), event.getY());

            if (handle == ResizeHandleDecoration.HANDLE_NONE) {
                return false;
            }

            pointerId = event.getPointerId(0);
            startX = event.getX();
            startY = event.getY();

            startResize(holder.itemView, handle == ResizeHandleDecoration.HANDLE_LEFT);

            // the drawer and its pages would follow the finger
            recyclerView.getParent().requestDisallowInterceptTouchEvent(true);

            return true;
        }

        // If the resize was cancelled the rest of the touch still ends up here, and is ignored.
        @Override
        public void onTouchEvent(@NonNull RecyclerView recyclerView, @NonNull MotionEvent event) {
            if (resize == null) {
                return;
            }

            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    int index = event.findPointerIndex(pointerId);

                    if (index < 0 || getResizableTile() == null) {
                        cancelResize();
                    } else if (resize.update(event.getX(index) - startX,
                            event.getY(index) - startY)) {
                        Vibrations.getInstance().vibrate();
                        recyclerView.invalidate();
                    }

                    break;

                case MotionEvent.ACTION_POINTER_UP:
                    // the finger on the handle was lifted, but another one was not
                    if (event.getPointerId(event.getActionIndex()) == pointerId) {
                        finishResize();
                    }

                    break;

                case MotionEvent.ACTION_UP:
                    finishResize();

                    break;

                case MotionEvent.ACTION_CANCEL:
                    cancelResize();

                    break;
            }
        }
    }

    private class TouchListener extends RecyclerView.SimpleOnItemTouchListener {
        private final GestureDetector detector;

        private TouchListener() {
            this.detector = new GestureDetector(activity, new GestureListener());

            // otherwise the second of two quick taps is not reported as a tap
            detector.setOnDoubleTapListener(null);
        }

        // Taking the event cancels the touch for the icons and tiles,
        // so nothing is opened after a long press or while editing.
        @Override
        public boolean onInterceptTouchEvent(@NonNull RecyclerView recyclerView,
                                             @NonNull MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                longPressed = false;
            }

            boolean tapHandled = detector.onTouchEvent(event);

            return tapHandled || longPressed;
        }
    }

    private class GestureListener extends GestureDetector.SimpleOnGestureListener {
        @Nullable
        private RecyclerView.ViewHolder findHolder(@NonNull MotionEvent event) {
            View view = recyclerView.findChildViewUnder(event.getX(), event.getY());

            return view != null ? recyclerView.getChildViewHolder(view) : null;
        }

        @Override
        public void onLongPress(@NonNull MotionEvent event) {
            RecyclerView.ViewHolder holder = findHolder(event);

            if (holder == null || !select(holder)) {
                return;
            }

            longPressed = true;

            if (adapter.isMovable(holder)) {
                itemTouchHelper.startDrag(holder);
            } else {
                Vibrations.getInstance().vibrate();

                // the drawer would follow the finger
                recyclerView.getParent().requestDisallowInterceptTouchEvent(true);
            }
        }

        @Override
        public boolean onSingleTapUp(@NonNull MotionEvent event) {
            if (!adapter.isEditing()) {
                return false;
            }

            RecyclerView.ViewHolder holder = findHolder(event);

            if (holder == null) {
                stop();

                return true;
            }

            View button = ((FolderListAdapter.ViewHolder) holder).getTouchedSizeButton(event);

            Vibrations.getInstance().vibrate();

            if (button != null) {
                showSizes(button);
            } else {
                select(holder);
            }

            return true;
        }
    }

    private class DragCallback extends ItemTouchHelper.Callback {
        @Override
        public boolean isLongPressDragEnabled() {
            return false;
        }

        @Override
        public boolean isItemViewSwipeEnabled() {
            return false;
        }

        @Override
        public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
            if (!adapter.isMovable(viewHolder)) {
                return 0;
            }

            return makeFlag(ItemTouchHelper.ACTION_STATE_DRAG, ItemTouchHelper.DOWN | ItemTouchHelper.UP | ItemTouchHelper.START | ItemTouchHelper.END);
        }

        // The default target is the tile with the most overlap,
        // which keeps changing if they have different sizes.
        @Override
        public boolean canDropOver(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder current, @NonNull RecyclerView.ViewHolder target) {
            return false;
        }

        @Override
        public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
            return false;
        }

        // called for every finger movement and while scrolling at the edges
        @Override
        public void onChildDraw(@NonNull Canvas canvas, @NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder,
                                float dX, float dY, int actionState, boolean isCurrentlyActive) {
            super.onChildDraw(canvas, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);

            if (isCurrentlyActive && viewHolder == dragged) {
                updateTarget(viewHolder, dX, dY);
            }
        }

        @Override
        public void onSelectedChanged(@Nullable RecyclerView.ViewHolder viewHolder, int actionState) {
            super.onSelectedChanged(viewHolder, actionState);

            cancelMove();

            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG
                    && viewHolder != null) {
                dragged = viewHolder;

                viewHolder.itemView.forceLayout();
                adapter.focus(viewHolder);

                Vibrations.getInstance().vibrate();

                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
            } else {
                dragged = null;
            }
        }

        @Override
        public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView, int viewSize, int viewSizeOutOfBounds, int totalSize, long msSinceStartScroll) {
            return Math.min(super.interpolateOutOfBoundsScroll(recyclerView, viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll), MAX_AUTOSCROLL);
        }

        @Override
        public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
            super.clearView(recyclerView, viewHolder);

            adapter.reset(viewHolder);

            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
        }
    }
}
