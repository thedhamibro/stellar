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

package com.stario.launcher.sheet.drawer.search.recyclers.adapters;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.StyleSpan;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.apps.LauncherApplication;
import com.stario.launcher.apps.ProfileApplicationManager;
import com.stario.launcher.apps.ProfileManager;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.preferences.Vibrations;
import com.stario.launcher.sheet.drawer.RecyclerApplicationAdapter;
import com.stario.launcher.sheet.drawer.search.Initials;
import com.stario.launcher.sheet.drawer.search.JaroWinklerDistance;
import com.stario.launcher.sheet.drawer.search.SearchFragment;
import com.stario.launcher.sheet.drawer.search.Searchable;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.recyclers.async.InflationType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public class AppAdapter extends RecyclerApplicationAdapter
        implements Searchable {
    private final SharedPreferences preferences;
    private final ThemedActivity activity;
    private List<LauncherApplication> applications;
    private LauncherApplication onlyFullMatch;
    private RecyclerView recyclerView;
    private String currentQuery;
    private boolean hasCloseMatches;

    public AppAdapter(ThemedActivity activity) {
        super(activity, null, InflationType.SYNCED);

        this.activity = activity;
        this.applications = new ArrayList<>();
        this.currentQuery = "";
        this.preferences = activity.getApplicationContext()
                .getSharedPreferences(Entry.SEARCH);
    }

    @Override
    protected LauncherApplication getApplication(int index) {
        return applications.get(index);
    }

    @Override
    protected boolean allowApplicationStateEditing() {
        return false;
    }

    @Override
    protected int getLabelLineCount() {
        return 1;
    }

    @Override
    public int getTotalItemCount() {
        return applications.size();
    }

    @SuppressLint("NotifyDataSetChanged")
    @Override
    public void update(String query) {
        List<LauncherApplication> filteredList = new ArrayList<>();

        List<LauncherApplication> exact = new ArrayList<>();
        List<LauncherApplication> starting = new ArrayList<>();
        List<LauncherApplication> initials = new ArrayList<>();
        List<LauncherApplication> containing = new ArrayList<>();
        List<LauncherApplication> close = new ArrayList<>();

        String filterPattern = query == null ? "" : query.trim().toLowerCase();

        if (!filterPattern.isEmpty()) {

            List<ProfileApplicationManager> profileManagers =
                    ProfileManager.getInstance().getProfiles();

            boolean showHiddenItems = preferences.getBoolean(SearchFragment.SEARCH_HIDDEN_APPS, false);

            for (ProfileApplicationManager manager : profileManagers) {
                for (int index = 0; index < (showHiddenItems ?
                        manager.getSize() : manager.getActualSize()); index++) {
                    LauncherApplication application = showHiddenItems ?
                            manager.get(index, true) : manager.get(index);

                    if (application != null) {
                        String lowercaseLabel = application.getLabel().toLowerCase();

                        if (lowercaseLabel.trim().equals(filterPattern)) {
                            exact.add(application);
                        } else if (lowercaseLabel.startsWith(filterPattern)) {
                            starting.add(application);
                        } else if (Initials.matches(application.getLabel(), filterPattern)) {
                            initials.add(application);
                        } else if (lowercaseLabel.contains(filterPattern)) {
                            containing.add(application);
                        } else if (JaroWinklerDistance.getScore(lowercaseLabel, filterPattern) > 0.87d) {
                            close.add(application);
                        }
                    }
                }
            }

            // how well the name matches comes first, then how often the app is opened
            SharedPreferences launches = activity.getApplicationContext()
                    .getSharedPreferences(Entry.APP_LAUNCHES);
            Comparator<LauncherApplication> mostUsed = Comparator.comparingInt(
                    (LauncherApplication application) -> application.getLaunchCount(launches)).reversed();

            for (List<LauncherApplication> matches : Arrays.asList(exact, starting, initials, containing, close)) {
                matches.sort(mostUsed);
                filteredList.addAll(matches);
            }

            // a full name counts only if no other app name continues from it
            onlyFullMatch = exact.size() == 1 && starting.isEmpty() ? exact.get(0) : null;

            if (filteredList.size() >
                    SearchFragment.MAX_APP_QUERY_ITEMS) {
                filteredList = filteredList.subList(0, SearchFragment.MAX_APP_QUERY_ITEMS);
            }
        }

        if (filterPattern.isEmpty()) {
            onlyFullMatch = null;
        }

        applications = filteredList;
        hasCloseMatches = !close.isEmpty();
        currentQuery = filterPattern;

        Runnable runnable = () -> {
            notifyDataSetChanged();
            updateRecyclerVisibility();
        };

        if (recyclerView != null && recyclerView.isAnimating()) {
            recyclerView.post(runnable);
        } else {
            runnable.run();
        }
    }

    /**
     * Launches the top result. Works from the data, so it doesn't depend
     * on the row having been laid out yet.
     */
    @Override
    public boolean submit() {
        if (applications.isEmpty()) {
            return false;
        }

        launch(applications.get(0));

        return true;
    }

    /**
     * @return {@code true} if the top result is named exactly what was typed
     */
    public boolean hasExactMatch() {
        return !applications.isEmpty() &&
                applications.get(0).getLabel().trim().equalsIgnoreCase(currentQuery);
    }

    /**
     * Launches the app whose full name was typed, if the name is unambiguous.
     *
     * @return {@code true} if an app was launched
     */
    public boolean launchFullMatch() {
        if (onlyFullMatch == null) {
            return false;
        }

        launch(onlyFullMatch);

        return true;
    }

    /**
     * A close match next to a real one still counts as a second result
     *
     * @param includeClose whether a lone close match counts
     */
    public boolean hasOnlyMatch(boolean includeClose) {
        return applications.size() == 1 && (includeClose || !hasCloseMatches);
    }

    /**
     * Launches the app that is the only result left, if it still is
     */
    public void launchOnlyMatch() {
        if (applications.size() == 1) {
            launch(applications.get(0));
        }
    }

    private void launch(LauncherApplication application) {
        Vibrations.getInstance().vibrate();
        application.launch(activity);
    }

    private void updateRecyclerVisibility() {
        if (recyclerView != null) {
            if (getItemCount() == 0 && recyclerView.getVisibility() != View.GONE) {
                recyclerView.setVisibility(View.GONE);
            } else if (getItemCount() > 0 && recyclerView.getVisibility() != View.VISIBLE) {
                recyclerView.setVisibility(View.VISIBLE);
            }
        }
    }

    @Override
    public void onBind(@NonNull ApplicationViewHolder viewHolder, int index) {
        super.onBind(viewHolder, index);

        String label = getApplication(index).getLabel();
        int substringStart = label.toLowerCase().indexOf(currentQuery);

        if (substringStart >= 0) {
            SpannableStringBuilder builder = new SpannableStringBuilder(label);
            builder.setSpan(new StyleSpan(android.graphics.Typeface.BOLD),
                    substringStart, substringStart + currentQuery.length(),
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

            viewHolder.setLabel(builder);
        }
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        this.recyclerView = recyclerView;

        updateRecyclerVisibility();

        super.onAttachedToRecyclerView(recyclerView);
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        updateRecyclerVisibility();

        this.recyclerView = null;
        super.onDetachedFromRecyclerView(recyclerView);
    }
}