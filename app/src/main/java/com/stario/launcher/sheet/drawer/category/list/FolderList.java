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
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;

import com.stario.launcher.R;
import com.stario.launcher.apps.CategoryManager;
import com.stario.launcher.apps.FolderSizes;
import com.stario.launcher.sheet.drawer.DrawerPage;

public class FolderList extends DrawerPage {
    private FolderEditController editController;
    private FolderGridLayoutManager manager;
    private FolderListAdapter adapter;

    @NonNull
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        postponeEnterTransition();

        View rootView = super.onCreateView(inflater, container, savedInstanceState);

        int columns = getColumns(getResources().getConfiguration());

        adapter = new FolderListAdapter(activity, this, columns);
        manager = new FolderGridLayoutManager(columns, adapter::getSize);

        drawer.setLayoutManager(manager);
        drawer.setItemAnimator(null);

        drawer.setAdapter(adapter);

        editController = new FolderEditController(activity, drawer, manager, adapter);

        drawer.post(this::startPostponedEnterTransition);
        CategoryManager.getInstance().addOnReadyListener(this::showLayout);

        return rootView;
    }

    /**
     * Leaves edit mode, unless a folder is being dragged.
     *
     * @return {@code true} if a folder was being edited
     */
    public boolean stopEditing() {
        return editController != null && editController.onBackPressed();
    }

    // four columns across the long side of the screen would be huge
    private int getColumns(@NonNull Configuration configuration) {
        int columns = FolderSizes.getColumns(activity.getApplicationContext());

        return configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                ? columns * 2 : columns;
    }

    private void updateColumns(@NonNull Configuration configuration) {
        // the view might not exist
        if (editController == null) {
            return;
        }

        int columns = getColumns(configuration);

        if (columns != manager.getColumnCount()) {
            editController.cancelResize();

            adapter.setColumns(columns);
            manager.setColumnCount(columns);
        }
    }

    // the activity is not recreated when rotating
    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        updateColumns(newConfig);
    }

    // back from an app or from the settings
    @Override
    public void onResume() {
        super.onResume();

        updateColumns(getResources().getConfiguration());

        CategoryManager.getInstance().refreshOrder();
    }

    // the screen can turn off with a finger still on a resize handle
    @Override
    public void onPause() {
        if (editController != null) {
            editController.cancelResize();
        }

        super.onPause();
    }

    // called when the drawer closes, so the new order is ready before it opens again
    @Override
    public void scrollToTop() {
        super.scrollToTop();

        if (editController != null) {
            editController.stop();
        }

        CategoryManager.getInstance().refreshOrder();
    }

    @Override
    public void onDestroyView() {
        editController.stop();
        editController = null;
        manager = null;
        adapter = null;

        super.onDestroyView();
    }

    @Override
    protected int getLayoutResID() {
        return R.layout.drawer_folder_list;
    }
}
