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

import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.stario.launcher.Stario;
import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.utils.Utils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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

    /**
     * The layout as it was right before the last import
     */
    public static final String BEFORE_IMPORT = "com.stario.LAYOUT_BEFORE_IMPORT";
    /**
     * The layout as it was when it was last exported
     */
    public static final String AT_EXPORT = "com.stario.LAYOUT_AT_EXPORT";

    private CategoryTransfer() {
    }

    private static ProfileApplicationManager getProfile() {
        return ProfileManager.getInstance().getProfile(ProfileManager.getOwner());
    }

    /**
     * @param stario   Needed for the folder sizes, or {@code null} to leave them out
     * @param columns  Let the chat change the number of columns, only used with the sizes
     * @param launches Counts to include, or {@code null} to leave them out
     * @param hidden   Include the hidden apps
     * @param screen   Screen size in dp, or {@code null} to leave it out
     */
    @NonNull
    public static String export(@Nullable Stario stario, boolean columns,
                                @Nullable SharedPreferences launches,
                                boolean hidden, @Nullable String screen) {
        columns &= stario != null;

        ProfileApplicationManager profile = getProfile();
        StringBuilder text = new StringBuilder("Sort my Android apps into categories");
        text.append(stario != null ?
                ", then pick a size and a place for each folder.\n\n" : ".\n\n");

        text.append("Rules:\n")
                .append("- Give every app below the category that fits it best, from the list of categories.\n")
                .append("- Suggest a new category, with a short name, only if nothing in the list fits.\n")
                .append("- The current category may be wrong. Use Unsorted only if you cannot tell what an app does.\n")
                .append("- Copy the package names exactly.\n");

        if (launches != null) {
            text.append("- \"Opens\" is how often I opened the app. Folders with the apps I open most ")
                    .append("matter most to me.\n");
        }

        if (stario != null) {
            appendSizeRules(text, FolderSizes.getColumns(stario), columns);
            text.append("- List the folder entries in the order I should see them, top to bottom. ")
                    .append("Put what I need most near the top.\n");
        }

        if (hidden) {
            text.append("- Apps marked hidden are not shown in the drawer. Sort them too, ")
                    .append("but don't count them when you size folders.\n");
        }

        if (screen != null) {
            text.append("- My phone screen is ").append(screen).append(" dp.\n");
        }

        text.append("- Reply with ONLY a JSON array, one entry per app")
                .append(stario != null ? " and one per folder" : "")
                .append(columns ? " and one for the columns" : "")
                .append(", and nothing else, like this:\n")
                .append("[{\"package\":\"com.example.app\",\"category\":\"Games\"}")
                .append(stario != null ? ",{\"folder\":\"Games\",\"size\":\"2x2\"}" : "")
                .append(columns ? ",{\"columns\":4}" : "")
                .append("]\n");

        text.append("\nCategories:\n");
        for (String name : getAvailableCategories().keySet()) {
            text.append("- ").append(clean(name)).append('\n');
        }

        if (stario != null) {
            appendFolders(text, new FolderSizes(stario));
        }

        text.append("\nApps (package | name | current category")
                .append(launches != null ? " | opens" : "")
                .append("):\n");

        int size = hidden ? profile.getActualSize() : profile.getSize();
        for (int index = 0; index < size; index++) {
            LauncherApplication application = profile.get(index, hidden);

            if (application != LauncherApplication.FALLBACK_APP) {
                text.append(application.getInfo().packageName)
                        .append(" | ").append(clean(application.getLabel()))
                        .append(" | ").append(clean(getCategoryName(application)));

                if (launches != null) {
                    text.append(" | ").append(application.getLaunchCount(launches));
                }

                if (hidden && !profile.isVisibleToUser(application)) {
                    text.append(" | hidden");
                }

                text.append('\n');
            }
        }

        return text.toString();
    }

    private static void appendSizeRules(StringBuilder text, int columns, boolean changeable) {
        text.append("- Folders are tiles on a grid ").append(columns).append(" cells wide.");

        if (changeable) {
            text.append(" You can change that to any number from ").append(FolderSizes.MIN_COLUMNS)
                    .append(" to ").append(FolderSizes.MAX_COLUMNS)
                    .append(", more columns make everything smaller.");
        }

        text.append(" A size is WIDTHxHEIGHT in cells, width 1 to the number of columns")
                .append(", height 1 to ").append(FolderSizes.MAX_SIZE).append(".\n")
                .append("- I can open apps straight from a tile. A 2x2 tile shows about 6 apps, ")
                .append("a 4x2 about 10. A 1x1 tile is only a preview.\n")
                .append("- Give important folders more room and keep rarely needed ones small. ")
                .append("Most folders should be 2x2 or smaller, or the drawer gets very long.\n");
    }

    private static void appendFolders(StringBuilder text, FolderSizes sizes) {
        CategoryManager categoryManager = CategoryManager.getInstance();
        Category mostUsed = categoryManager.getMostUsed();
        List<Category> folders = new ArrayList<>(categoryManager.getAll());

        text.append("\nFolders (name | current size | number of apps):\n");

        if (mostUsed.getSize() > 0) {
            appendFolder(text, sizes, mostUsed);
            // it fills itself
            text.append("(")
                    .append(clean(categoryManager.getCategoryName(mostUsed.identifier)))
                    .append(" can be resized, but never put an app in it)\n");
        }

        for (Category category : folders) {
            appendFolder(text, sizes, category);
        }
    }

    private static void appendFolder(StringBuilder text, FolderSizes sizes, Category category) {
        String name = CategoryManager.getInstance().getCategoryName(category.identifier);

        if (name != null) {
            text.append(clean(name))
                    .append(" | ").append(sizes.get(category))
                    .append(" | ").append(category.getSize())
                    .append('\n');
        }
    }

    /**
     * Works out what an answer would change, without changing anything.
     *
     * @throws JSONException if there is no complete list in the text, or nothing in it is known
     */
    @NonNull
    public static Plan read(@NonNull Stario stario, @NonNull String answer) throws JSONException {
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
        Map<String, FolderSizes.Size> wanted = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<String> order = new ArrayList<>();
        Category mostUsed = categoryManager.getMostUsed();
        String mostUsedName = categoryManager.getCategoryName(mostUsed.identifier);
        Plan plan = new Plan();

        for (int index = 0; index < entries.length(); index++) {
            JSONObject entry = entries.optJSONObject(index);

            if (entry != null && entry.has("columns")) {
                int columns = entry.optInt("columns");

                if (columns >= FolderSizes.MIN_COLUMNS && columns <= FolderSizes.MAX_COLUMNS) {
                    plan.columns = columns;
                } else {
                    plan.skipped++;
                }

                continue;
            }

            String folder = getText(entry, "folder");

            if (!folder.isEmpty()) {
                order.add(folder);

                // an entry without a size only gives the place
                if (getText(entry, "size").isEmpty()) {
                    continue;
                }

                FolderSizes.Size size = FolderSizes.parse(
                        getText(entry, "size").toLowerCase(Locale.ROOT));

                if (size != null) {
                    wanted.put(folder, size);
                } else {
                    plan.skipped++;
                }

                continue;
            }

            String packageName = getText(entry, "package");
            String category = getText(entry, "category");
            LauncherApplication application = profile.get(packageName);

            if (category.isEmpty() || category.equalsIgnoreCase(mostUsedName) ||
                    application == LauncherApplication.FALLBACK_APP) {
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

        if (known.isEmpty() && order.isEmpty() && plan.columns == 0) {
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

        FolderSizes sizes = new FolderSizes(stario);
        plan.oldColumns = FolderSizes.getColumns(stario);
        if (plan.columns == plan.oldColumns) {
            plan.columns = 0;
        }

        // widths have to fit the grid as it will be
        int columns = plan.columns != 0 ? plan.columns : plan.oldColumns;

        for (Map.Entry<String, FolderSizes.Size> entry : wanted.entrySet()) {
            String name = entry.getKey();
            FolderSizes.Size size = new FolderSizes.Size(
                    Math.min(entry.getValue().width, columns), entry.getValue().height);
            UUID identifier;
            FolderSizes.Size current;

            if (name.equalsIgnoreCase(mostUsedName)) {
                identifier = mostUsed.identifier;
                current = sizes.get(mostUsed);
            } else {
                identifier = categoryManager.getIdentifier(name, true);
                if (identifier == null) {
                    identifier = available.get(name);
                }

                if (identifier == null && !newCategories.containsKey(name)) {
                    plan.skipped++;

                    continue;
                }

                Category category = identifier != null ? categoryManager.get(identifier) : null;
                current = category != null ? sizes.get(category) : FolderSizes.getDefault();
            }

            if (!size.equals(current)) {
                plan.resizes.add(new Resize(name, identifier, current, size));
            }
        }

        planOrder(plan, order, available, newCategories);

        for (int index = 0; index < profile.getSize(); index++) {
            LauncherApplication application = profile.get(index);

            if (application != LauncherApplication.FALLBACK_APP &&
                    !known.containsKey(application.getInfo().packageName)) {
                plan.unanswered++;
            }
        }

        return plan;
    }

    // Most used always stays on top, so it has no place to pick
    private static void planOrder(Plan plan, List<String> names, Map<String, UUID> available,
                                  Map<String, String> newCategories) {
        CategoryManager categoryManager = CategoryManager.getInstance();
        List<UUID> current = new ArrayList<>();

        for (Category category : categoryManager.getAll()) {
            current.add(category.identifier);
        }

        List<Object> order = new ArrayList<>();

        for (String name : names) {
            UUID identifier = categoryManager.getIdentifier(name, true);
            if (identifier == null) {
                identifier = available.get(name);
            }

            // a new folder has no identifier yet, so it is kept by name
            Object folder = identifier != null ? identifier : newCategories.get(name);

            if (folder != null && !order.contains(folder) &&
                    !categoryManager.getMostUsed().identifier.equals(folder)) {
                order.add(folder);
            }
        }

        List<Object> before = new ArrayList<>(current);
        before.retainAll(order);

        // a folder can also appear only because apps are moved into it
        Set<UUID> filled = new HashSet<>();
        for (Move move : plan.moves) {
            filled.add(move.identifier);
        }

        List<Object> wanted = new ArrayList<>(order);
        wanted.removeIf(folder -> !(folder instanceof String) && !current.contains(folder)
                && !filled.contains(folder));

        // changed if the listed folders are not already first and in that order
        if (!wanted.isEmpty() && (!wanted.equals(before) ||
                !current.subList(0, before.size()).equals(before))) {
            plan.order.addAll(order);
        }
    }

    /**
     * Must be called on the UI thread, like the callback will be.
     */
    public static void apply(@NonNull Stario stario, @NonNull Plan plan, @NonNull Runnable onDone) {
        save(stario, BEFORE_IMPORT);

        Map<String, UUID> created = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        for (String name : plan.newCategories) {
            created.put(name, CategoryManager.getInstance().addCustomCategory(name));
        }

        applyNext(plan.moves.iterator(), created, () -> {
            FolderSizes sizes = new FolderSizes(stario);

            if (plan.columns != 0) {
                FolderSizes.setColumns(stario, plan.columns);
            }

            for (Resize resize : plan.resizes) {
                UUID identifier = resize.identifier != null ?
                        resize.identifier : created.get(resize.folder);

                if (identifier != null) {
                    sizes.set(identifier, resize.size);
                }
            }

            if (!plan.order.isEmpty()) {
                List<UUID> order = new ArrayList<>();

                for (Object folder : plan.order) {
                    order.add(folder instanceof UUID ?
                            (UUID) folder : created.get((String) folder));
                }

                CategoryManager.getInstance().reorder(order);
            }

            FolderSizes.notifyListeners();
            onDone.run();
        });
    }

    /**
     * Keeps where every app is, the folder order and sizes and the column count.
     *
     * @param slot {@link #BEFORE_IMPORT} or {@link #AT_EXPORT}, the older copy is replaced
     */
    public static void save(@NonNull Stario stario, @NonNull String slot) {
        ProfileApplicationManager profile = getProfile();

        try {
            JSONObject apps = new JSONObject();
            for (int index = 0; index < profile.getActualSize(); index++) {
                LauncherApplication application = profile.get(index, true);

                if (application != LauncherApplication.FALLBACK_APP) {
                    apps.put(application.getInfo().packageName,
                            application.getCategory().toString());
                }
            }

            JSONArray order = new JSONArray();
            for (Category category : CategoryManager.getInstance().getAll()) {
                order.put(category.identifier.toString());
            }

            JSONObject layout = new JSONObject()
                    .put("apps", apps)
                    .put("names", new JSONObject(CategoryManager.getInstance().getCustomNames()))
                    .put("order", order)
                    .put("sizes", new JSONObject(new FolderSizes(stario).getSaved()))
                    .put("columns", FolderSizes.getColumns(stario));

            stario.getSettings().edit().putString(slot, layout.toString()).apply();
        } catch (JSONException exception) {
            Log.e("CategoryTransfer", "save", exception);
        }
    }

    public static boolean isSaved(@NonNull Stario stario, @NonNull String slot) {
        return stario.getSettings().contains(slot);
    }

    /**
     * Puts a saved layout back. Apps installed since then stay where they are.
     * Must be called on the UI thread, like the callback will be.
     *
     * @throws JSONException if nothing usable is saved, in which case nothing changes
     */
    public static void restore(@NonNull Stario stario, @NonNull String slot,
                               @NonNull Runnable onDone) throws JSONException {
        JSONObject layout = new JSONObject(stario.getSettings().getString(slot, ""));
        JSONObject apps = layout.getJSONObject("apps");
        JSONArray savedOrder = layout.getJSONArray("order");
        JSONObject savedSizes = layout.getJSONObject("sizes");
        int columns = layout.getInt("columns");

        List<Move> moves = new ArrayList<>();
        for (Iterator<String> packages = apps.keys(); packages.hasNext(); ) {
            String packageName = packages.next();
            LauncherApplication application = getProfile().get(packageName);

            if (application != LauncherApplication.FALLBACK_APP) {
                UUID identifier = UUID.fromString(apps.getString(packageName));

                if (!application.getCategory().equals(identifier)) {
                    moves.add(new Move(application, "", identifier));
                }
            }
        }

        List<UUID> order = new ArrayList<>();
        for (int index = 0; index < savedOrder.length(); index++) {
            order.add(UUID.fromString(savedOrder.getString(index)));
        }

        Map<String, String> sizes = new LinkedHashMap<>();
        for (Iterator<String> folders = savedSizes.keys(); folders.hasNext(); ) {
            String folder = folders.next();
            sizes.put(folder, savedSizes.getString(folder));
        }

        // older copies have no names, then no category is deleted
        JSONObject savedNames = layout.optJSONObject("names");
        Map<String, String> names = new HashMap<>();
        if (savedNames != null) {
            for (Iterator<String> identifiers = savedNames.keys(); identifiers.hasNext(); ) {
                String identifier = identifiers.next();
                names.put(identifier, savedNames.getString(identifier));
            }

            // before moving, so no app lands in a category without a name
            CategoryManager.getInstance().addMissingNames(names);
        }

        applyNext(moves.iterator(), new TreeMap<>(), () -> {
            if (savedNames != null) {
                CategoryManager.getInstance().deleteEmptyCategories(stario, names.keySet());
            }

            new FolderSizes(stario).replace(sizes);
            FolderSizes.setColumns(stario, columns);
            CategoryManager.getInstance().reorder(order);
            FolderSizes.notifyListeners();
            onDone.run();
        });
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

    public static final class Resize {
        private final String folder;
        private final UUID identifier;
        private final FolderSizes.Size oldSize;
        private final FolderSizes.Size size;

        private Resize(String folder, @Nullable UUID identifier,
                       FolderSizes.Size oldSize, FolderSizes.Size size) {
            this.folder = folder;
            this.identifier = identifier;
            this.oldSize = oldSize;
            this.size = size;
        }

        @NonNull
        public String getFolder() {
            return folder;
        }

        @NonNull
        public String getOldSize() {
            return oldSize.toString();
        }

        @NonNull
        public String getNewSize() {
            return size.toString();
        }
    }

    public static final class Plan {
        public final List<Move> moves = new ArrayList<>();
        public final List<Resize> resizes = new ArrayList<>();
        public final List<String> newCategories = new ArrayList<>();

        private final List<Object> order = new ArrayList<>();
        private int columns;
        private int oldColumns;
        private int unchanged;
        private int unanswered;
        private int skipped;

        private Plan() {
        }

        public boolean changesOrder() {
            return !order.isEmpty();
        }

        /**
         * @return The new number of columns, or 0 if it stays
         */
        public int getColumns() {
            return columns;
        }

        public int getOldColumns() {
            return oldColumns;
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
