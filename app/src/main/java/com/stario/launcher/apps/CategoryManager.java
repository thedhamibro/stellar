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

import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.UserHandle;

import androidx.annotation.NonNull;

import com.stario.launcher.R;
import com.stario.launcher.Stario;
import com.stario.launcher.apps.interfaces.LauncherApplicationListener;
import com.stario.launcher.apps.interfaces.LauncherProfileListener;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.utils.Utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CategoryManager {
    private static final HashMap<Integer, Integer> DEFAULT_CATEGORIES = new HashMap<>() {{
        putIfAbsent(MANAGED_CATEGORY, R.string.managed);
        putIfAbsent(NO_CATEGORY, R.string.unsorted);
        putIfAbsent(0, R.string.games);
        putIfAbsent(1, R.string.audio);
        putIfAbsent(2, R.string.video);
        putIfAbsent(3, R.string.images);
        putIfAbsent(4, R.string.social);
        putIfAbsent(5, R.string.news);
        putIfAbsent(6, R.string.maps);
        putIfAbsent(7, R.string.productivity);
        putIfAbsent(8, R.string.accessibility);
        putIfAbsent(9, R.string.finance);
        putIfAbsent(10, R.string.health);
        putIfAbsent(11, R.string.personalization);
        putIfAbsent(12, R.string.sports);
    }};
    private static final int NO_CATEGORY = -1;
    private static final int MANAGED_CATEGORY = -2;
    private static CategoryManager instance = null;

    private final Map<UserHandle, LauncherApplicationListener> profileListeners;
    private final HashMap<String, String> resolvedCategoryResources;
    private final CategoryMappings.Comparator<Category> comparator;
    private final List<CategoryListener> categoryListeners;
    private final SharedPreferences customCategoryNames;
    private final SharedPreferences remappedCategories;
    private final List<Category> categories;
    private final MostUsedCategory mostUsed;
    private final Runnable orderRefresher;

    private String mostUsedName;

    private CategoryManager(@NonNull Stario stario) {
        this.categories = Collections.synchronizedList(new ArrayList<>());
        this.remappedCategories = stario.getSharedPreferences(Entry.CATEGORIES);
        this.customCategoryNames = stario.getSharedPreferences(Entry.CATEGORY_NAMES);
        this.resolvedCategoryResources = new HashMap<>();
        this.profileListeners = new HashMap<>();
        this.categoryListeners = new ArrayList<>();
        this.orderRefresher = this::updateOrder;

        CategoryMappings.from(stario);
        comparator = CategoryMappings.getCategoryComparator();
        mostUsed = new MostUsedCategory();

        for (ProfileApplicationManager manager : ProfileManager.getInstance().getProfiles()) {
            registerProfile(manager);
        }

        ProfileManager.getInstance()
                .addLauncherProfileListener(new LauncherProfileListener() {
                    @Override
                    public void onInserted(UserHandle handle) {
                        ProfileApplicationManager manager = ProfileManager
                                .getInstance().getProfile(handle);

                        if (manager != null) {
                            registerProfile(manager);
                        }
                    }

                    @Override
                    public void onRemoved(UserHandle handle) {
                        unregisterProfile(handle);
                    }
                });
    }

    public static CategoryManager from(Stario stario) {
        if (instance == null) {
            instance = new CategoryManager(stario);
        }

        DEFAULT_CATEGORIES.forEach((id, resource) ->
                instance.resolvedCategoryResources.put(Utils.intToUUID(id).toString(),
                        stario.getResources().getString(resource))
        );
        // kept apart from the names above, or apps could be moved into it by name
        instance.mostUsedName = stario.getResources().getString(R.string.most_used);

        return instance;
    }

    public static CategoryManager getInstance() {
        if (instance == null) {
            throw new RuntimeException("Applications not initialized.");
        }

        return instance;
    }

    private void registerProfile(ProfileApplicationManager manager) {
        LauncherApplicationListener listener = new LauncherApplicationListener() {
            @Override
            public void onUpdated(LauncherApplication application) {
                for (Category category : categories) {
                    notifyUpdated(category, application);
                }

                notifyUpdated(mostUsed, application);
            }

            private void notifyUpdated(Category category, LauncherApplication application) {
                if (category.applications.contains(application)) {
                    for (Category.CategoryItemListener itemListener : category.listeners) {
                        itemListener.onUpdated(application);
                    }
                }
            }
        };

        manager.addApplicationListener(listener);
        manager.addOnReadyListener(m -> refreshOrder());
        profileListeners.put(manager.handle, listener);
    }

    /**
     * Sorts the apps again if the launch counts or the {@link SortMode} changed.
     * Runs later on the UI thread, multiple calls in a row only sort once.
     */
    public void refreshOrder() {
        UiUtils.removeUICallback(orderRefresher);
        UiUtils.post(orderRefresher);
    }

    private void updateOrder() {
        CategoryMappings.reloadSortMode();

        for (Category category : categories) {
            category.sort();
        }

        // the last profile to load refreshes again
        if (isReady()) {
            mostUsed.update(categories);
        }
    }

    // while loading, wait for the whole list instead of refreshing for every app
    private void refreshOrderIfReady() {
        if (isReady()) {
            refreshOrder();
        }
    }

    /**
     * @return The category with the most opened apps. Empty if nothing was opened yet.
     */
    public Category getMostUsed() {
        return mostUsed;
    }

    public static boolean isMostUsedShown(@NonNull Stario stario) {
        return MostUsedCategory.isShown(stario);
    }

    public void setMostUsedShown(@NonNull Stario stario, boolean shown) {
        MostUsedCategory.setShown(stario, shown);
        refreshOrder();
    }

    private void unregisterProfile(UserHandle handle) {
        LauncherApplicationListener listener = profileListeners.remove(handle);
        ProfileApplicationManager manager = ProfileManager.getInstance().getProfile(handle);

        if (manager != null && listener != null) {
            manager.removeApplicationListener(listener);
        }
    }

    public void addOnReadyListener(CategoryManager.OnLoadReadyListener readyListener) {
        if (isReady()) {
            readyListener.onReady();

            return;
        }

        for (ProfileApplicationManager manager : ProfileManager.getInstance().getProfiles()) {
            manager.addOnReadyListener(m -> {
                if (isReady()) {
                    readyListener.onReady();
                }
            });
        }
    }

    public boolean isReady() {
        for (ProfileApplicationManager manager : ProfileManager.getInstance().getProfiles()) {
            if (!manager.isReady()) {
                return false;
            }
        }

        return true;
    }

    public Category get(int index) {
        return categories.get(index);
    }

    public Category get(UUID identifier) {
        if (mostUsed.identifier.equals(identifier)) {
            return mostUsed;
        }

        for (Category category : categories) {
            if (category.identifier.equals(identifier)) {
                return category;
            }
        }

        return null;
    }

    public UUID getIdentifier(String name) {
        return getIdentifier(name, false);
    }

    public UUID getIdentifier(String name, boolean includeDefaults) {
        if (name == null) {
            return null;
        }

        ArrayList<UUID> testedDefaults = new ArrayList<>();

        for (Category category : categories) {
            String categoryName = getCategoryName(category.identifier);

            if (categoryName != null && categoryName.equalsIgnoreCase(name)) {
                return category.identifier;
            }

            if (resolvedCategoryResources.containsKey(category.identifier.toString())) {
                testedDefaults.add(category.identifier);
            }
        }

        if (includeDefaults) {
            for (Map.Entry<String, String> tester : resolvedCategoryResources.entrySet()) {
                if (tester.getValue().equalsIgnoreCase(name) &&
                        !testedDefaults.contains(UUID.fromString(tester.getKey()))) {

                    return UUID.fromString(tester.getKey());
                }
            }
        }

        return null;
    }

    public String getCategoryName(UUID identifier) {
        if (mostUsed.identifier.equals(identifier)) {
            return mostUsedName;
        }

        String name = customCategoryNames.getString(identifier.toString(), null);

        if (name == null) {
            name = resolvedCategoryResources.get(identifier.toString());
        }

        return name;
    }

    private int indexOf(UUID identifier) {
        for (int index = 0; index < size(); index++) {
            if (get(index).identifier.equals(identifier)) {
                return index;
            }
        }

        return NO_CATEGORY;
    }

    public int indexOf(Category category) {
        return categories.indexOf(category);
    }

    public List<Category> getAll() {
        return Collections.unmodifiableList(categories);
    }

    public String getSuggestion(String input) {
        if (input == null) {
            return null;
        }

        for (String tester : resolvedCategoryResources.values()) {
            if (tester.toLowerCase().startsWith(input.toLowerCase())) {
                return tester;
            }
        }

        for (Category category : categories) {
            String name = getCategoryName(category.identifier);

            if (name != null && name.toLowerCase().startsWith(input.toLowerCase())) {
                return name;
            }
        }

        return null;
    }

    private String getRemappedCategoryKey(@NonNull ApplicationInfo info, @NonNull UserHandle handle) {
        return handle.equals(ProfileManager.getOwner()) ?
                info.packageName : info.packageName + ":" + handle.hashCode();
    }

    public @NonNull UUID getCategoryIdentifier(@NonNull ApplicationInfo applicationInfo, @NonNull UserHandle handle) {
        String key = getRemappedCategoryKey(applicationInfo, handle);

        if (remappedCategories.contains(key)) {
            String identifier = remappedCategories.getString(key, null);

            try {
                return UUID.fromString(identifier);
            } catch (IllegalArgumentException exception) {
                remappedCategories.edit()
                        .remove(key)
                        .apply();
            }
        }

        if (!handle.equals(ProfileManager.getOwner())) {
            return Utils.intToUUID(MANAGED_CATEGORY);
        }

        return Utils.intToUUID(applicationInfo.category);
    }

    public int size() {
        return categories.size();
    }

    private synchronized int addCategory(UUID identifier) {
        Category categoryToAdd = new Category(identifier);

        int left = 0;
        int right = size() - 1;

        while (left <= right) {
            int middle = (left + right) / 2;

            Category categoryAtMiddle = get(middle);
            int compareValue = comparator.compare(categoryAtMiddle, categoryToAdd);

            if (compareValue < 0) {
                left = middle + 1;
            } else if (compareValue > 0) {
                right = middle - 1;
            } else {
                return middle;
            }
        }

        categories.add(left, categoryToAdd);

        for (CategoryListener listener : categoryListeners) {
            listener.onCreated(categoryToAdd);
        }

        return left;
    }

    public UUID addCustomCategory(String name) {
        UUID identifier = getIdentifier(name, true);
        if (identifier == null) {
            // a category without apps is not listed, but keeps its name
            for (Map.Entry<String, String> saved : getCustomNames().entrySet()) {
                if (saved.getValue().equalsIgnoreCase(name)) {
                    return UUID.fromString(saved.getKey());
                }
            }

            identifier = UUID.randomUUID();

            customCategoryNames.edit()
                    .putString(identifier.toString(), name).apply();
        } else {
            if (indexOf(identifier) == NO_CATEGORY) {
                addCategory(identifier);
            }
        }

        return identifier;
    }

    /**
     * @return Names the user gave to categories, by identifier
     */
    Map<String, String> getCustomNames() {
        Map<String, String> names = new HashMap<>();

        for (Map.Entry<String, ?> entry : customCategoryNames.getAll().entrySet()) {
            if (entry.getValue() instanceof String) {
                names.put(entry.getKey(), (String) entry.getValue());
            }
        }

        return names;
    }

    /**
     * Brings back names that were deleted. Names that still exist are not changed.
     */
    void addMissingNames(Map<String, String> names) {
        SharedPreferences.Editor editor = customCategoryNames.edit();

        names.forEach((identifier, name) -> {
            if (!customCategoryNames.contains(identifier)) {
                editor.putString(identifier, name);
            }
        });

        editor.apply();
    }

    /**
     * Forgets the custom categories that have no apps and are not listed in {@code keep}.
     * Default categories are never removed. Must be called on the UI thread.
     */
    void deleteEmptyCategories(Stario stario, Set<String> keep) {
        Set<String> used = new HashSet<>();

        // hidden and work apps are not all in a folder, but still belong to one
        for (ProfileApplicationManager manager : ProfileManager.getInstance().getProfiles()) {
            for (int index = 0; index < manager.getActualSize(); index++) {
                used.add(manager.get(index, true).getCategory().toString());
            }
        }

        for (String identifier : getCustomNames().keySet()) {
            if (keep.contains(identifier) || used.contains(identifier) ||
                    resolvedCategoryResources.containsKey(identifier)) {
                continue;
            }

            int index = indexOf(UUID.fromString(identifier));
            if (index != NO_CATEGORY) {
                Category category = get(index);

                for (CategoryListener listener : categoryListeners) {
                    listener.onPrepareRemoval(category);
                }

                category.clearListeners();
                categories.remove(index);

                for (CategoryListener listener : categoryListeners) {
                    listener.onRemoved(category);
                }
            }

            customCategoryNames.edit().remove(identifier).apply();
            // the order of the apps inside it
            stario.getSharedPreferences(Entry.CATEGORY_MAP, identifier).edit().clear().apply();

            // apps that were uninstalled can still point to it
            for (Map.Entry<String, ?> entry : remappedCategories.getAll().entrySet()) {
                if (identifier.equals(entry.getValue())) {
                    remappedCategories.edit().remove(entry.getKey()).apply();
                }
            }
        }
    }

    public void updateCategory(LauncherApplication application, UUID uuid) {
        if (uuid == null || application.getCategory().equals(uuid)) {
            return;
        }

        remappedCategories.edit()
                .putString(getRemappedCategoryKey(application.info, application.handle), uuid.toString())
                .apply();

        UUID category = getCategoryIdentifier(application.info, application.handle);

        if (!application.category.equals(category)) {
            removeApplication(application);
            application.category = category;
            addApplication(application);
        }
    }

    public void updateCategory(UUID categoryIdentifier, String text) {
        if (getIdentifier(text, true) != null) {
            return;
        }

        customCategoryNames.edit()
                .putString(categoryIdentifier.toString(), text)
                .apply();

        for (CategoryListener listener : categoryListeners) {
            listener.onChanged(get(categoryIdentifier));
        }
    }

    public synchronized void addApplication(LauncherApplication application) {
        ProfileApplicationManager manager =
                ProfileManager.getInstance()
                        .getProfile(application.getProfile());

        if (manager != null && manager.isVisibleToUser(application)) {
            UiUtils.post(() -> {
                int index = indexOf(application.getCategory());

                if (index == NO_CATEGORY) {
                    index = addCategory(application.getCategory());
                }

                Category category = get(index);
                category.addApplication(application);

                refreshOrderIfReady();
            });
        }
    }

    public synchronized void removeApplication(LauncherApplication application) {
        int index = indexOf(application.getCategory());

        if (index != NO_CATEGORY) {
            UiUtils.post(() -> {
                Category category = get(index);
                category.removeApplication(application);

                if (category.getSize() == 0) {
                    for (CategoryListener listener : categoryListeners) {
                        listener.onPrepareRemoval(category);
                    }

                    category.clearListeners();
                    categories.remove(index);

                    for (CategoryListener listener : categoryListeners) {
                        listener.onRemoved(category);
                    }
                }

                refreshOrderIfReady();
            });
        }
    }

    /**
     * Puts the listed folders first, in that order. The rest keep their order after them.
     */
    void reorder(List<UUID> order) {
        List<Category> sorted = new ArrayList<>(categories);
        sorted.sort(Comparator.comparingInt(category -> {
            int index = order.indexOf(category.identifier);

            return index >= 0 ? index : order.size();
        }));

        // the list is a view on some screens, so it is changed in place
        for (int index = 0; index < sorted.size(); index++) {
            categories.set(index, sorted.get(index));
        }

        comparator.updatePermutation();
    }

    public void swap(int index1, int index2) {
        Collections.swap(categories, index1, index2);

        comparator.updatePermutation();
    }

    public void addOnCategoryUpdateListener(CategoryListener updateListener) {
        if (updateListener != null) {
            categoryListeners.add(updateListener);
        }
    }

    public void removeOnCategoryUpdateListener(CategoryListener updateListener) {
        if (updateListener != null) {
            categoryListeners.remove(updateListener);
        }
    }

    /**
     * These callbacks do not guarantee that will be run on the UI thread
     */
    public interface CategoryListener {
        default void onCreated(Category category) {
        }

        default void onChanged(Category category) {
        }

        /**
         * This will always be called before {@link #onRemoved(Category)}
         */
        default void onPrepareRemoval(Category category) {
        }

        /**
         * This will always be called after {@link #onPrepareRemoval(Category)}
         */
        default void onRemoved(Category category) {
        }
    }

    public interface OnLoadReadyListener {
        void onReady();
    }
}