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

package com.stario.launcher.apps;

import android.content.pm.ApplicationInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.utils.Utils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes the app list with its categories as text for an AI chat to sort,
 * and reads the answer back.
 * <p>
 * Only the owner profile is covered. Work apps share package names with
 * personal ones, so an answer keyed by package could not tell them apart,
 * and they already have the Managed category.
 */
public final class CategoryTransfer {
    private static final int MANAGED_CATEGORY = -2;

    private static final Pattern LIST_START = Pattern.compile("\\[\\s*\\{");

    private static final String INSTRUCTIONS =
            "Sort my Android apps into categories.\n\n" +
                    "Rules:\n" +
                    "- Give every app below the category that fits it best, from the list of categories.\n" +
                    "- Suggest a new category, with a short name, only if nothing in the list fits.\n" +
                    "- The current category may be wrong. Use Unsorted only if you cannot tell what an app does.\n" +
                    "- Copy the package names exactly.\n" +
                    "- Reply with ONLY a JSON array, one entry per app and nothing else, like this:\n" +
                    "[{\"package\":\"com.example.app\",\"category\":\"Games\"}]\n";

    private CategoryTransfer() {
    }

    private static ProfileApplicationManager getProfile() {
        return ProfileManager.getInstance().getProfile(ProfileManager.getOwner());
    }

    @NonNull
    public static String export() {
        ProfileApplicationManager profile = getProfile();
        StringBuilder text = new StringBuilder(INSTRUCTIONS);

        text.append("\nCategories:\n");
        for (String name : getAvailableCategories().keySet()) {
            text.append("- ").append(clean(name)).append('\n');
        }

        text.append("\nApps (package | name | current category):\n");
        for (int index = 0; index < profile.getSize(); index++) {
            LauncherApplication application = profile.get(index);

            if (application != LauncherApplication.FALLBACK_APP) {
                text.append(application.getInfo().packageName)
                        .append(" | ").append(clean(application.getLabel()))
                        .append(" | ").append(clean(getCategoryName(application)))
                        .append('\n');
            }
        }

        return text.toString();
    }

    /**
     * Works out what an answer would change, without changing anything.
     *
     * @throws JSONException if there is no complete list in the text, or no app in it is known
     */
    @NonNull
    public static Plan read(@NonNull String answer) throws JSONException {
        // chats like to wrap the list in a sentence or a code block
        Matcher start = LIST_START.matcher(answer);
        if (!start.find()) {
            throw new JSONException("No list found");
        }

        JSONArray entries = new JSONArray(answer.substring(start.start()));

        CategoryManager categoryManager = CategoryManager.getInstance();
        ProfileApplicationManager profile = getProfile();
        Map<String, UUID> available = getAvailableCategories();
        Map<String, String> newCategories = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, Move> known = new LinkedHashMap<>();
        Plan plan = new Plan();

        for (int index = 0; index < entries.length(); index++) {
            JSONObject entry = entries.optJSONObject(index);
            String packageName = getText(entry, "package");
            String category = getText(entry, "category");
            LauncherApplication application = profile.get(packageName);

            if (category.isEmpty() || application == LauncherApplication.FALLBACK_APP) {
                plan.skipped++;

                continue;
            }

            UUID identifier = categoryManager.getIdentifier(category, true);
            if (identifier == null) {
                // a renamed default category that has no apps right now
                identifier = available.get(category);
            }

            // if an app is listed twice, the last one counts
            known.put(packageName, new Move(application, category, identifier));
        }

        if (known.isEmpty()) {
            throw new JSONException("No known apps in the list");
        }

        for (Move move : known.values()) {
            if (move.application.getCategory().equals(move.identifier)) {
                plan.unchanged++;

                continue;
            }

            if (move.identifier == null) {
                newCategories.putIfAbsent(move.category, move.category);
            }

            plan.moves.add(move);
        }

        plan.newCategories.addAll(newCategories.values());

        for (int index = 0; index < profile.getSize(); index++) {
            LauncherApplication application = profile.get(index);

            if (application != LauncherApplication.FALLBACK_APP &&
                    !known.containsKey(application.getInfo().packageName)) {
                plan.unanswered++;
            }
        }

        return plan;
    }

    /**
     * Must be called on the UI thread, like the callback will be.
     */
    public static void apply(@NonNull Plan plan, @NonNull Runnable onDone) {
        Map<String, UUID> created = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        for (String name : plan.newCategories) {
            created.put(name, CategoryManager.getInstance().addCustomCategory(name));
        }

        applyNext(plan.moves.iterator(), created, onDone);
    }

    // CategoryManager looks up the category index first and posts the change for later.
    // Moving the apps in a plain loop would leave it with outdated indexes as soon as
    // a category appears or empties, so each app waits for the previous one to settle.
    private static void applyNext(Iterator<Move> moves, Map<String, UUID> created, Runnable onDone) {
        if (!moves.hasNext()) {
            onDone.run();

            return;
        }

        Move move = moves.next();

        // might have been uninstalled since the answer was read
        LauncherApplication application = getProfile()
                .get(move.application.getInfo().packageName);

        if (application != LauncherApplication.FALLBACK_APP) {
            CategoryManager.getInstance().updateCategory(application,
                    move.identifier != null ? move.identifier : created.get(move.category));
        }

        UiUtils.post(() -> applyNext(moves, created, onDone));
    }

    private static Map<String, UUID> getAvailableCategories() {
        CategoryManager categoryManager = CategoryManager.getInstance();
        Map<String, UUID> available = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        UUID managed = Utils.intToUUID(MANAGED_CATEGORY);

        for (Category category : categoryManager.getAll()) {
            String name = categoryManager.getCategoryName(category.identifier);

            if (name != null && !category.identifier.equals(managed)) {
                available.putIfAbsent(name, category.identifier);
            }
        }

        // defaults without apps are not in getAll(), but their ids are consecutive
        int id = ApplicationInfo.CATEGORY_UNDEFINED;
        String name;

        while ((name = categoryManager.getCategoryName(Utils.intToUUID(id))) != null) {
            available.putIfAbsent(name, Utils.intToUUID(id));
            id++;
        }

        return available;
    }

    private static String getCategoryName(LauncherApplication application) {
        CategoryManager categoryManager = CategoryManager.getInstance();
        String name = categoryManager.getCategoryName(application.getCategory());

        return name != null ? name : categoryManager.getCategoryName(
                Utils.intToUUID(ApplicationInfo.CATEGORY_UNDEFINED));
    }

    private static String getText(@Nullable JSONObject entry, String key) {
        Object value = entry != null ? entry.opt(key) : null;

        return value instanceof String ? clean((String) value) : "";
    }

    private static String clean(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    public static final class Move {
        private final LauncherApplication application;
        private final String category;
        private final UUID identifier;

        private Move(LauncherApplication application, String category, @Nullable UUID identifier) {
            this.application = application;
            this.category = category;
            this.identifier = identifier;
        }

        @NonNull
        public String getLabel() {
            return application.getLabel();
        }

        @NonNull
        public String getOldCategory() {
            return getCategoryName(application);
        }

        @NonNull
        public String getNewCategory() {
            return category;
        }
    }

    public static final class Plan {
        public final List<Move> moves = new ArrayList<>();
        public final List<String> newCategories = new ArrayList<>();

        private int unchanged;
        private int unanswered;
        private int skipped;

        private Plan() {
        }

        /**
         * @return Apps that are already in the right category
         */
        public int getUnchanged() {
            return unchanged;
        }

        /**
         * @return Visible apps the answer left out
         */
        public int getUnanswered() {
            return unanswered;
        }

        /**
         * @return Entries without a category or with an app that is not installed
         */
        public int getSkipped() {
            return skipped;
        }
    }
}
