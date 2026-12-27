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

package com.stario.launcher.apps;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public class Category {
    public final @NonNull UUID identifier;

    private final CategoryMappings.ApplicationComparator comparator;

    final List<LauncherApplication> applications;
    final List<CategoryItemListener> listeners;

    private SortMode sortedBy;

    public Category(@NonNull UUID identifier) {
        this.identifier = identifier;
        this.applications = Collections.synchronizedList(new ArrayList<>());
        this.listeners = Collections.synchronizedList(new ArrayList<>());
        this.comparator = CategoryMappings.getCategoryApplicationComparator(this);
        this.sortedBy = CategoryMappings.getSortMode();
    }

    public int getSize() {
        return applications.size();
    }

    @Nullable
    public LauncherApplication get(int index) {
        if (index < applications.size()) {
            return applications.get(index);
        } else {
            return LauncherApplication.FALLBACK_APP;
        }
    }

    public List<LauncherApplication> getAll() {
        return Collections.unmodifiableList(applications);
    }

    synchronized void addApplication(LauncherApplication applicationToAdd) {
        // the list might be sorted by outdated launch counts, so the search can miss it
        if (applications.contains(applicationToAdd)) {
            return;
        }

        int index = getInsertionIndex(applications, applicationToAdd);

        for (CategoryItemListener listener : listeners) {
            listener.onPrepareInsertion(applicationToAdd);
        }

        applications.add(index, applicationToAdd);

        for (CategoryItemListener listener : listeners) {
            listener.onInserted(applicationToAdd);
        }
    }

    private int getInsertionIndex(List<LauncherApplication> list, LauncherApplication application) {
        int left = 0;
        int right = list.size() - 1;

        while (left <= right) {
            int middle = (left + right) / 2;
            int compareValue = comparator.compare(list.get(middle), application);

            if (compareValue < 0) {
                left = middle + 1;
            } else if (compareValue > 0) {
                right = middle - 1;
            } else {
                return middle;
            }
        }

        return left;
    }

    /**
     * Applies the current {@link SortMode} and launch counts. Listeners are only
     * called if the order changes.
     */
    synchronized void sort() {
        SortMode mode = CategoryMappings.getSortMode();

        // inserting and swapping already keep the custom order
        if (mode == SortMode.CUSTOM && sortedBy == SortMode.CUSTOM) {
            return;
        }

        sortedBy = mode;

        List<LauncherApplication> sorted = new ArrayList<>(applications);

        if (mode == SortMode.CUSTOM) {
            // Apps without a saved place have no consistent order next to the ones
            // that have it, so a regular sort can fail. Insert them last, one by one.
            List<LauncherApplication> pending = sorted;
            pending.sort(CategoryMappings::compareByLabel);
            pending.sort(Comparator.comparing(application -> !comparator.isPlaced(application)));

            sorted = new ArrayList<>();
            for (LauncherApplication application : pending) {
                sorted.add(getInsertionIndex(sorted, application), application);
            }
        } else {
            sorted.sort(comparator);
        }

        setApplications(sorted);
    }

    synchronized void setApplications(List<LauncherApplication> updated) {
        boolean changed = updated.size() != applications.size();

        for (int index = 0; index < updated.size() && !changed; index++) {
            changed = updated.get(index) != applications.get(index);
        }

        if (!changed) {
            return;
        }

        synchronized (applications) {
            applications.clear();
            applications.addAll(updated);
        }

        // an open folder closes and removes its listener if nothing is left
        for (CategoryItemListener listener : new ArrayList<>(listeners)) {
            listener.onRearranged();
        }
    }

    synchronized void removeApplication(LauncherApplication applicationToRemove) {
        for (int index = 0; index < applications.size(); index++) {
            LauncherApplication application = applications.get(index);

            if (application.getInfo().packageName.equals(applicationToRemove.getInfo().packageName) &&
                    application.getProfile().equals(applicationToRemove.getProfile())) {

                for (CategoryItemListener listener : listeners) {
                    listener.onPrepareRemoval(application);
                }

                applications.remove(index);

                for (CategoryItemListener listener : listeners) {
                    listener.onRemoved(application);
                }

                return;
            }
        }
    }

    /**
     * @return {@code true} if this only shows apps that belong to other categories
     */
    public boolean isVirtual() {
        return false;
    }

    /**
     * @return {@code true} if the user can move apps around. Moving them saves the
     * whole order, so doing it in another mode would overwrite the custom one.
     */
    public boolean isReorderable() {
        return sortedBy == SortMode.CUSTOM;
    }

    public void swap(int index1, int index2) {
        if (!isReorderable()) {
            return;
        }

        Collections.swap(applications, index1, index2);

        comparator.updatePermutation();

        for (CategoryItemListener listener : listeners) {
            listener.onSwapped(index1, index2);
        }
    }

    public int indexOf(LauncherApplication application) {
        return applications.indexOf(application);
    }

    public void addCategoryItemListener(CategoryItemListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeCategoryItemListener(CategoryItemListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    void clearListeners() {
        listeners.clear();
    }

    @Override
    public int hashCode() {
        return identifier.hashCode();
    }

    @Override
    public boolean equals(@Nullable Object object) {
        return object instanceof Category && ((Category) object).identifier.equals(identifier);
    }

    /**
     * These callbacks do not guarantee that will be run on the UI thread
     */
    public interface CategoryItemListener {
        /**
         * This will always be called before {@link #onInserted(LauncherApplication)}
         */
        default void onPrepareInsertion(LauncherApplication application) {
        }

        /**
         * This will always be called after {@link #onPrepareInsertion(LauncherApplication)}
         */
        default void onInserted(LauncherApplication application) {
        }

        /**
         * This will always be called before {@link #onRemoved(LauncherApplication)}
         */
        default void onPrepareRemoval(LauncherApplication application) {
        }

        /**
         * This will always be called after {@link #onPrepareRemoval(LauncherApplication)}
         */
        default void onRemoved(LauncherApplication application) {
        }

        default void onUpdated(LauncherApplication application) {
        }

        default void onSwapped(int index1, int index2) {
        }

        /**
         * The list was replaced: any number of applications moved, appeared or left
         */
        default void onRearranged() {
        }
    }
}