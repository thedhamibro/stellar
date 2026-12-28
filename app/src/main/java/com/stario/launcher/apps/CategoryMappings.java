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

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.stario.launcher.Stario;
import com.stario.launcher.exceptions.NoExistingInstanceException;
import com.stario.launcher.preferences.Entry;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CategoryMappings {
    private static CategoryMappings instance;
    private final SharedPreferencesProvider provider;
    private final SharedPreferences launches;
    private final Stario stario;

    private SortMode sortMode;

    private CategoryMappings(Stario stario, SharedPreferencesProvider provider) {
        this.stario = stario;
        this.provider = provider;
        this.launches = stario.getSharedPreferences(Entry.APP_LAUNCHES);
        this.sortMode = SortMode.getSaved(stario);
    }

    public static void from(Stario stario) {
        if (instance == null) {
            instance = new CategoryMappings(stario, (name) ->
                    stario.getSharedPreferences(
                            Entry.CATEGORY_MAP.toSubPreference(name), Context.MODE_PRIVATE)
            );
        }
    }

    /**
     * Picks up a changed setting. Categories have to be sorted again afterwards.
     */
    static void reloadSortMode() {
        instance.sortMode = SortMode.getSaved(instance.stario);
    }

    static SortMode getSortMode() {
        return instance.sortMode;
    }

    static boolean isMostUsedShown() {
        return MostUsedCategory.isShown(instance.stario);
    }

    static int getLaunchCount(LauncherApplication application) {
        return application.getLaunchCount(instance.launches);
    }

    static int compareByLabel(LauncherApplication a, LauncherApplication b) {
        int result = a.getLabel().compareToIgnoreCase(b.getLabel());

        if (result == 0) {
            result = a.compareTo(b);
        }

        return result != 0 ? result :
                a.getInfo().packageName.compareTo(b.getInfo().packageName);
    }

    static int compareByUsage(LauncherApplication a, LauncherApplication b) {
        int result = Integer.compare(getLaunchCount(b), getLaunchCount(a));

        return result != 0 ? result : compareByLabel(a, b);
    }

    /**
     * @return A comparator for sorting {@link Category} objects.
     * @throws NoExistingInstanceException If the singleton instance has not been initialized.
     */
    public static Comparator<Category> getCategoryComparator() throws NoExistingInstanceException {
        if (instance == null) {
            throw new NoExistingInstanceException(CategoryMappings.class);
        }

        return new MapComparator(instance.provider);
    }

    /**
     * @param category The category for which to retrieve the application comparator.
     * @return A comparator for sorting {@link LauncherApplication} objects by the current {@link SortMode}.
     * @throws NoExistingInstanceException If the singleton instance has not been initialized.
     */
    static ApplicationComparator getCategoryApplicationComparator(Category category) {
        if (instance == null) {
            throw new NoExistingInstanceException(CategoryMappings.class);
        }

        return new ApplicationComparator(instance.provider, category);
    }

    private interface SharedPreferencesProvider {
        SharedPreferences provide(@NonNull String name);
    }

    public static abstract class Comparator<T> implements java.util.Comparator<T> {
        abstract void updatePermutation();
    }

    static class ApplicationComparator extends Comparator<LauncherApplication> {
        private final Map<String, Integer> indexCache;
        private final SharedPreferences categoryMap;
        private final Category category;

        private ApplicationComparator(
                SharedPreferencesProvider provider,
                Category category
        ) {
            this.category = category;
            this.indexCache = new HashMap<>();
            this.categoryMap = provider.provide(category.identifier.toString());

            for (Map.Entry<String, ?> entry : categoryMap.getAll().entrySet()) {
                Object value = entry.getValue();

                if (value instanceof Integer) {
                    indexCache.put(entry.getKey(), (Integer) value);
                }
            }
        }

        private String getApplicationKey(LauncherApplication application) {
            return application.getProfile().equals(ProfileManager.getOwner()) ?
                    application.getInfo().packageName :
                    application.getInfo().packageName + ":" + application.getProfile().hashCode();
        }

        /**
         * @return {@code true} if the application has a place in the custom order
         */
        boolean isPlaced(LauncherApplication application) {
            return indexCache.containsKey(getApplicationKey(application));
        }

        @Override
        public int compare(LauncherApplication a, LauncherApplication b) {
            switch (instance.sortMode) {
                case MOST_USED:
                    return compareByUsage(a, b);
                case ALPHABETICAL:
                    return compareByLabel(a, b);
                default:
                    return compareByCustomOrder(a, b);
            }
        }

        private int compareByCustomOrder(LauncherApplication a, LauncherApplication b) {
            Integer aIndex = indexCache.get(getApplicationKey(a));
            Integer bIndex = indexCache.get(getApplicationKey(b));

            if (aIndex != null && bIndex != null) {
                return Integer.compare(aIndex, bIndex);
            }

            return a.compareTo(b);
        }

        @Override
        void updatePermutation() {
            List<LauncherApplication> applications = category.getAll();

            SharedPreferences.Editor editor = categoryMap.edit();
            editor.clear();
            indexCache.clear();

            for (int index = 0; index < applications.size(); index++) {
                LauncherApplication application = applications.get(index);
                String key = getApplicationKey(application);

                editor.putInt(key, index);
                indexCache.put(key, index);
            }

            editor.apply();
        }
    }

    private static class MapComparator
            extends Comparator<Category> {

        private final Map<String, Integer> indexCache;
        private final SharedPreferences categoryMap;

        private MapComparator(SharedPreferencesProvider provider) {
            this.indexCache = new HashMap<>();
            this.categoryMap = provider.provide("CATEGORIES");

            for (Map.Entry<String, ?> entry : categoryMap.getAll().entrySet()) {
                Object value = entry.getValue();

                if (value instanceof Integer) {
                    indexCache.put(entry.getKey(), (Integer) value);
                }
            }
        }

        @Override
        public int compare(Category a, Category b) {
            Integer aIndex = indexCache.get(a.identifier.toString());
            Integer bIndex = indexCache.get(b.identifier.toString());

            if (aIndex != null && bIndex != null) {
                return Integer.compare(aIndex, bIndex);
            }

            // Folders without a saved place go last. Comparing them with the
            // saved ones in any other way would give no consistent order.
            if (aIndex != null || bIndex != null) {
                return aIndex != null ? -1 : 1;
            }

            return a.identifier.compareTo(b.identifier);
        }

        @Override
        void updatePermutation() {
            List<Category> categories = CategoryManager.getInstance().getAll();

            SharedPreferences.Editor editor = categoryMap.edit();
            editor.clear();
            indexCache.clear();

            for (int index = 0; index < categories.size(); index++) {
                Category category = categories.get(index);
                String key = category.identifier.toString();

                editor.putInt(key, index);
                indexCache.put(key, index);
            }

            editor.apply();
        }
    }
}
