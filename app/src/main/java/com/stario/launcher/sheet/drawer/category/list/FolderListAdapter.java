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

package com.stario.launcher.sheet.drawer.category.list;

import android.annotation.SuppressLint;
import android.graphics.Rect;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.R;
import com.stario.launcher.apps.Category;
import com.stario.launcher.apps.CategoryManager;
import com.stario.launcher.apps.FolderSizes;
import com.stario.launcher.preferences.Vibrations;
import com.stario.launcher.sheet.drawer.category.Categories;
import com.stario.launcher.sheet.drawer.category.folder.Folder;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.ui.icons.AdaptiveIconView;
import com.stario.launcher.ui.recyclers.async.AsyncRecyclerAdapter;
import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.ui.utils.animation.Animation;
import com.stario.launcher.ui.utils.animation.FragmentTransition;
import com.stario.launcher.ui.utils.animation.SharedElementTransition;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class FolderListAdapter extends AsyncRecyclerAdapter<FolderListAdapter.ViewHolder> {
    private static final float TARGET_ELEVATION = 10;
    private static final float TARGET_SCALE = 0.9f;
    private static final int PADDING_DP = 6;
    private static final int SMALL_PADDING_DP = 3;
    private static final int NAME_SP = 12;
    private static final int SMALL_NAME_SP = 10;
    private static final int SIZE_BUTTON_MARGIN_DP = 8;

    private final Category.CategoryItemListener mostUsedListener;
    private final CategoryManager.CategoryListener listener;
    private final CategoryManager categoryManager;
    private final ThemedActivity activity;
    private final FolderList folderList;
    private final FolderSizes sizes;
    private final Folder folder;

    private RecyclerView recyclerView;
    private boolean showMostUsed;
    // new sizes come from importing categories
    private final Runnable sizeListener = this::notifyDataSetChanged;
    private Category selected;
    private int columns;

    public FolderListAdapter(ThemedActivity activity, FolderList folderList, int columns) {
        super(activity);

        this.activity = activity;
        this.folderList = folderList;
        this.columns = columns;

        this.categoryManager = CategoryManager.getInstance();
        this.sizes = new FolderSizes(activity.getApplicationContext());
        this.folder = new Folder();

        this.listener = new CategoryManager.CategoryListener() {
            int preparedRemovalIndex = -1;

            @Override
            public void onCreated(Category category) {
                int index = getPosition(category);

                if (index >= 0) {
                    UiUtils.post(() -> notifyItemInserted(index));
                }
            }

            @Override
            public void onChanged(Category category) {
                int index = getPosition(category);

                if (index >= 0) {
                    UiUtils.post(() -> notifyItemChanged(index));
                }
            }

            @Override
            public void onPrepareRemoval(Category category) {
                if (preparedRemovalIndex < 0) {
                    preparedRemovalIndex = getPosition(category);
                }
            }

            @Override
            public void onRemoved(Category category) {
                if (preparedRemovalIndex >= 0) {
                    int index = preparedRemovalIndex;
                    preparedRemovalIndex = -1;

                    UiUtils.post(() -> notifyItemRemoved(index));
                } else {
                    //noinspection NotifyDataSetChanged
                    UiUtils.post(() -> notifyDataSetChanged());
                }
            }
        };

        this.mostUsedListener = new Category.CategoryItemListener() {
            @SuppressLint("NotifyDataSetChanged")
            @Override
            public void onRearranged() {
                boolean show = categoryManager.getMostUsed().getSize() > 0;

                if (showMostUsed != show) {
                    showMostUsed = show;

                    notifyDataSetChanged();
                }
            }
        };

        setHasStableIds(true);
    }

    // The Most used folder is not in the category manager's list,
    // it only takes the first position here and moves the others by one.
    private int getOffset() {
        return showMostUsed ? 1 : 0;
    }

    private Category getCategory(int position) {
        return position < getOffset() ? categoryManager.getMostUsed()
                : categoryManager.get(position - getOffset());
    }

    @NonNull
    FolderSizes.Size getSize(int position) {
        return getShownSize(getCategory(position));
    }

    // Only narrowed here, so the saved size is back once there are enough columns again.
    @NonNull
    private FolderSizes.Size getShownSize(@NonNull Category category) {
        FolderSizes.Size size = sizes.get(category);

        return size.width <= columns ? size : new FolderSizes.Size(columns, size.height);
    }

    /**
     * Updates the tiles for another number of columns. They have to be laid out again afterwards.
     */
    void setColumns(int columns) {
        this.columns = columns;

        if (recyclerView != null) {
            for (int index = 0; index < recyclerView.getChildCount(); index++) {
                ((ViewHolder) recyclerView.getChildViewHolder(recyclerView.getChildAt(index)))
                        .updateSize();
            }
        }
    }

    private int getPosition(Category category) {
        int index = categoryManager.indexOf(category);

        return index >= 0 ? index + getOffset() : index;
    }

    /**
     * @return The first position a folder can be moved to
     */
    int getFirstMovable() {
        return getOffset();
    }

    public boolean isMovable(RecyclerView.ViewHolder holder) {
        return holder.getBindingAdapterPosition() >= getFirstMovable();
    }

    public boolean move(RecyclerView.ViewHolder viewHolder, int target) {
        int position = viewHolder.getBindingAdapterPosition();

        // the folders can change while one is dragged
        if (position == target || !isMovable(viewHolder)
                || target < getFirstMovable()
                || Math.max(position, target) >= getItemCount()) {
            return false;
        }

        while (position - target != 0) {
            int newTarget = position - ((position - target) > 0 ? 1 : -1);

            categoryManager.swap(position - getOffset(), newTarget - getOffset());
            notifyItemMoved(position, newTarget);

            position = newTarget;
        }

        return true;
    }

    boolean isEditing() {
        return selected != null;
    }

    /**
     * Shows the size button on a folder, and hides it from the one that had it.
     *
     * @return {@code true} if the folder is selected
     */
    boolean select(@NonNull RecyclerView.ViewHolder holder) {
        Category folder = ((ViewHolder) holder).folder;

        // still being inflated, or already removed
        if (folder == null || holder.getBindingAdapterPosition() == RecyclerView.NO_POSITION) {
            return false;
        }

        selected = folder;
        updateSelection();

        return true;
    }

    void clearSelection() {
        selected = null;
        updateSelection();
    }

    private void updateSelection() {
        if (recyclerView != null) {
            for (int index = 0; index < recyclerView.getChildCount(); index++) {
                ((ViewHolder) recyclerView.getChildViewHolder(recyclerView.getChildAt(index)))
                        .updateSizeButton();
            }

            // the resize handles are drawn by a decoration
            recyclerView.invalidate();
        }
    }

    /**
     * @return Size of the selected folder, or {@code null} if there is none
     */
    @Nullable
    FolderSizes.Size getSelectedSize() {
        return selected != null ? getShownSize(selected) : null;
    }

    /**
     * Saves a new size for the selected folder. The tiles have to be laid out again afterwards.
     *
     * @return Position of the folder, or {@link RecyclerView#NO_POSITION} if it is gone
     */
    int resizeSelected(@NonNull FolderSizes.Size size) {
        ViewHolder holder = getSelectedHolder();

        if (holder == null) {
            return RecyclerView.NO_POSITION;
        }

        sizes.set(selected, size);
        holder.updateSize();

        return holder.getBindingAdapterPosition();
    }

    /**
     * @return Holder of the selected folder, or {@code null} if there is none or it is gone
     */
    @Nullable
    ViewHolder getSelectedHolder() {
        if (selected == null || recyclerView == null) {
            return null;
        }

        for (int index = 0; index < recyclerView.getChildCount(); index++) {
            ViewHolder holder = (ViewHolder) recyclerView
                    .getChildViewHolder(recyclerView.getChildAt(index));

            if (selected.equals(holder.folder)
                    && holder.getBindingAdapterPosition() != RecyclerView.NO_POSITION) {
                return holder;
            }
        }

        return null;
    }

    public void focus(RecyclerView.ViewHolder holder) {
        if (holder instanceof ViewHolder) {
            ViewHolder viewHolder = (ViewHolder) holder;

            holder.itemView.bringToFront();

            viewHolder.itemView.animate()
                    .scaleY(TARGET_SCALE)
                    .scaleX(TARGET_SCALE)
                    .translationZ(TARGET_ELEVATION)
                    .setDuration(Animation.MEDIUM.getDuration());
            viewHolder.category.animate()
                    .alpha(0)
                    .setDuration(Animation.MEDIUM.getDuration());
        }
    }

    public void reset(RecyclerView.ViewHolder holder) {
        if (holder instanceof ViewHolder) {
            ViewHolder viewHolder = (ViewHolder) holder;

            viewHolder.itemView.animate()
                    .scaleY(1f)
                    .scaleX(1f)
                    .translationZ(0)
                    .setDuration(Animation.MEDIUM.getDuration());
            viewHolder.category.animate()
                    .alpha(1f)
                    .setDuration(Animation.MEDIUM.getDuration());
        }
    }

    public class ViewHolder extends AsyncViewHolder {
        private TextView category;
        private View card;
        private RecyclerView recycler;
        private FolderListItemAdapter adapter;
        private GridLayoutManager manager;
        private Category folder;
        private TextView more;
        private TextView size;

        @Override
        protected void onInflated() {
            category = itemView.findViewById(R.id.category);
            card = itemView.findViewById(R.id.card);
            recycler = itemView.findViewById(R.id.items);
            more = itemView.findViewById(R.id.more);
            size = itemView.findViewById(R.id.size);

            manager = new GridLayoutManager(activity, 1) {
                @Override
                public boolean supportsPredictiveItemAnimations() {
                    return false;
                }
            };

            recycler.setLayoutManager(manager);
            recycler.setItemAnimator(null);

            adapter = new FolderListItemAdapter(activity);
            adapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
                @Override
                public void onChanged() {
                    updateFace();
                }
            });

            recycler.setAdapter(adapter);

            // how many icons fit is only known after the tile got its size
            recycler.addOnLayoutChangeListener((view, left, top, right, bottom,
                                                oldLeft, oldTop, oldRight, oldBottom) -> {
                int width = right - left;
                int height = bottom - top;

                if (width != oldRight - oldLeft || height != oldBottom - oldTop) {
                    UiUtils.post(() -> adapter.setArea(width, height));
                }
            });

            itemView.setHapticFeedbackEnabled(false);
            recycler.setHapticFeedbackEnabled(false);
        }

        private void updateFace() {
            FolderFace face = adapter.getFace();

            manager.setSpanCount(face.columns);

            if (face.overflow > 0) {
                ViewGroup.LayoutParams params = more.getLayoutParams();
                params.width = adapter.getSlotWidth();
                params.height = adapter.getSlotHeight();
                more.setLayoutParams(params);

                more.setText(activity.getString(R.string.folder_more_apps, face.overflow));
                more.setVisibility(View.VISIBLE);
            } else {
                more.setVisibility(View.GONE);
            }
        }

        public void updateCategory(Category category) {
            folder = category;

            applySize();
            adapter.setCategory(category);

            updateSizeButton();
        }

        private void updateSize() {
            // not inflated or not bound yet
            if (folder == null) {
                return;
            }

            applySize();

            updateSizeButton();
        }

        // the smallest tiles leave as much space as possible for the icons
        private void applySize() {
            FolderSizes.Size current = getShownSize(folder);
            boolean small = FolderFace.isSmall(current.width, current.height);
            int padding = Measurements.dpToPx(small ? SMALL_PADDING_DP : PADDING_DP);

            card.setPadding(padding, padding, padding, padding);
            category.setTextSize(TypedValue.COMPLEX_UNIT_SP, small ? SMALL_NAME_SP : NAME_SP);

            adapter.setSize(current);
        }

        private void updateSizeButton() {
            // not inflated or not bound yet
            if (folder == null) {
                return;
            }

            if (folder.equals(selected)) {
                FolderSizes.Size current = getShownSize(folder);

                size.setText(activity.getString(R.string.folder_size,
                        current.width, current.height));
                size.setVisibility(View.VISIBLE);
            } else {
                size.setVisibility(View.GONE);
            }
        }

        /**
         * @return The size button if it is shown and was touched, {@code null} otherwise
         */
        @Nullable
        View getTouchedSizeButton(@NonNull MotionEvent event) {
            if (size == null || size.getVisibility() != View.VISIBLE) {
                return null;
            }

            int[] location = new int[2];
            size.getLocationOnScreen(location);

            Rect area = new Rect(location[0], location[1],
                    location[0] + size.getWidth(), location[1] + size.getHeight());
            // the button is small, also take touches right next to it
            int margin = -Measurements.dpToPx(SIZE_BUTTON_MARGIN_DP);
            area.inset(margin, margin);

            return area.contains((int) event.getRawX(), (int) event.getRawY()) ? size : null;
        }
    }

    @Override
    public void onBind(@NonNull ViewHolder viewHolder, int index) {
        Category category = getCategory(index);

        viewHolder.category.setText(categoryManager.getCategoryName(category.identifier));

        View.OnClickListener clickListener = new View.OnClickListener() {
            private AdaptiveIconView getIcon(View view) {
                if (view instanceof AdaptiveIconView) {
                    return (AdaptiveIconView) view;
                }

                if (view instanceof ViewGroup) {
                    ViewGroup group = (ViewGroup) view;

                    for (int index = 0, count = group.getChildCount(); index < count; index++) {
                        AdaptiveIconView icon = getIcon(group.getChildAt(index));

                        if (icon != null) {
                            return icon;
                        }
                    }
                }

                return null;
            }

            @Override
            public void onClick(View view) {
                if (!folder.isAdded() && !folder.isRemoving()) {
                    Vibrations.getInstance().vibrate();

                    List<View> excluded = new ArrayList<>();

                    FragmentManager fragmentManager = folderList.getParentFragmentManager();
                    RecyclerView.LayoutManager layoutManager = viewHolder.recycler.getLayoutManager();

                    if (layoutManager != null) {
                        FragmentTransaction transaction = fragmentManager.beginTransaction();

                        for (int position = 0;
                             position < viewHolder.adapter.getItemCount();
                             position++) {

                            View group = layoutManager.findViewByPosition(position);

                            // not laid out yet
                            if (group == null) {
                                continue;
                            }

                            excluded.add(group);

                            AdaptiveIconView icon = getIcon(group);
                            if (icon != null && icon.getTransitionName() != null) {
                                transaction.addSharedElement(icon, icon.getTransitionName());
                                excluded.add(icon);
                            }
                        }

                        if (UiUtils.areAnimationsOn() && UiUtils.areTransitionsOn()) {
                            folder.setSharedElementEnterTransition(new SharedElementTransition(excluded));
                            folder.setEnterTransition(new FragmentTransition(true, excluded));

                            folderList.setExitTransition(new FragmentTransition(false, excluded));
                            folderList.setReenterTransition(new FragmentTransition(true));
                        } else {
                            folder.setSharedElementEnterTransition(null);
                            folder.setEnterTransition(null);

                            folderList.setExitTransition(null);
                            folderList.setReenterTransition(null);
                        }

                        folder.setSharedElementReturnTransition(null);

                        transaction.setReorderingAllowed(true);
                        transaction.addToBackStack(Categories.FOLDER_STACK_ID);

                        transaction.hide(folderList)
                                .add(R.id.categories, folder);
                        transaction.commit();

                        folder.updateCategory(category.identifier);
                    }
                }
            }
        };

        viewHolder.itemView.setOnClickListener(clickListener);
        viewHolder.recycler.setOnClickListener(clickListener);
        viewHolder.more.setOnClickListener(clickListener);

        viewHolder.updateCategory(category);
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        this.recyclerView = recyclerView;

        categoryManager.addOnCategoryUpdateListener(listener);

        Category mostUsed = categoryManager.getMostUsed();
        mostUsed.addCategoryItemListener(mostUsedListener);
        showMostUsed = mostUsed.getSize() > 0;

        FolderSizes.addListener(sizeListener);

        super.onAttachedToRecyclerView(recyclerView);
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        this.recyclerView = null;

        categoryManager.removeOnCategoryUpdateListener(listener);
        categoryManager.getMostUsed().removeCategoryItemListener(mostUsedListener);
        FolderSizes.removeListener(sizeListener);
        super.onDetachedFromRecyclerView(recyclerView);
    }

    @Override
    protected int getLayout(int viewType) {
        return R.layout.folder;
    }

    @Override
    protected Supplier<ViewHolder> getHolderSupplier(int viewType) {
        return ViewHolder::new;
    }

    @Override
    public long getItemId(int position) {
        return getCategory(position).identifier.hashCode();
    }

    @Override
    public int getTotalItemCount() {
        return categoryManager.size() + getOffset();
    }
}