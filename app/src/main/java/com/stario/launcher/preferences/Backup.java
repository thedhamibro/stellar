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

package com.stario.launcher.preferences;

import android.content.Context;
import android.content.SharedPreferences;

import com.stario.launcher.sheet.drawer.search.recyclers.adapters.WebAdapter;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Saves every preference store to a JSON file and reads it back.
 */
public class Backup {
    private static final int VERSION = 1;
    private static final String SUFFIX = ".xml";

    public static void export(Context context, OutputStream output) throws IOException, JSONException {
        JSONObject stores = new JSONObject();

        for (String name : getStoreNames(context)) {
            JSONObject store = new JSONObject();
            Map<String, ?> values = context.getSharedPreferences(name, Context.MODE_PRIVATE).getAll();

            for (Map.Entry<String, ?> value : values.entrySet()) {
                if (!isSecret(value.getKey())) {
                    store.put(value.getKey(), encode(value.getValue()));
                }
            }

            stores.put(name, store);
        }

        JSONObject backup = new JSONObject();
        backup.put("version", VERSION);
        backup.put("stores", stores);

        output.write(backup.toString(2).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Replaces all settings with the ones in the file. Nothing is changed if the file is invalid.
     */
    public static void restore(Context context, InputStream input) throws IOException, JSONException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        JSONObject backup = new JSONObject(reader.lines().collect(Collectors.joining("\n")));

        if (backup.getInt("version") != VERSION) {
            throw new JSONException("Unknown backup version");
        }

        JSONObject stores = backup.getJSONObject("stores");
        Map<String, Map<String, Object>> decoded = new LinkedHashMap<>();

        for (Iterator<String> names = stores.keys(); names.hasNext(); ) {
            String name = names.next();

            if (!isBackedUp(name)) {
                continue;
            }

            JSONObject store = stores.getJSONObject(name);
            Map<String, Object> values = new LinkedHashMap<>();

            for (Iterator<String> keys = store.keys(); keys.hasNext(); ) {
                String key = keys.next();

                if (!isSecret(key)) {
                    values.put(key, decode(store.getJSONObject(key)));
                }
            }

            decoded.put(name, values);
        }

        if (decoded.isEmpty()) {
            throw new JSONException("Nothing to restore");
        }

        // stores that did not exist yet when the backup was made go back to the defaults
        for (String name : getStoreNames(context)) {
            decoded.putIfAbsent(name, new LinkedHashMap<>());
        }

        for (Map.Entry<String, Map<String, Object>> store : decoded.entrySet()) {
            write(context.getSharedPreferences(store.getKey(), Context.MODE_PRIVATE), store.getValue());
        }
    }

    @SuppressWarnings("unchecked")
    private static void write(SharedPreferences preferences, Map<String, Object> values) {
        SharedPreferences.Editor editor = preferences.edit();

        for (String key : preferences.getAll().keySet()) {
            if (!isSecret(key)) {
                editor.remove(key);
            }
        }

        for (Map.Entry<String, Object> value : values.entrySet()) {
            String key = value.getKey();
            Object object = value.getValue();

            if (object instanceof Boolean) {
                editor.putBoolean(key, (Boolean) object);
            } else if (object instanceof Integer) {
                editor.putInt(key, (Integer) object);
            } else if (object instanceof Long) {
                editor.putLong(key, (Long) object);
            } else if (object instanceof Float) {
                editor.putFloat(key, (Float) object);
            } else if (object instanceof String) {
                editor.putString(key, (String) object);
            } else {
                editor.putStringSet(key, (Set<String>) object);
            }
        }

        // the launcher restarts right after, so write now
        editor.commit();
    }

    private static List<String> getStoreNames(Context context) {
        List<String> names = new ArrayList<>();
        String[] files = new File(context.getApplicationInfo().dataDir, "shared_prefs").list();

        if (files != null) {
            for (String file : files) {
                if (file.endsWith(SUFFIX)) {
                    String name = file.substring(0, file.length() - SUFFIX.length());

                    if (isBackedUp(name)) {
                        names.add(name);
                    }
                }
            }
        }

        return names;
    }

    private static boolean isBackedUp(String name) {
        // widget ids only work on the install that created them
        return Entry.isValid(name) && !name.contains("/") &&
                !name.startsWith(Entry.WIDGETS.toString());
    }

    private static boolean isSecret(String key) {
        return WebAdapter.KAGI_API_KEY.equals(key);
    }

    private static JSONObject encode(Object value) throws JSONException {
        JSONObject object = new JSONObject();

        if (value instanceof Boolean) {
            object.put("type", "boolean").put("value", value);
        } else if (value instanceof Integer) {
            object.put("type", "int").put("value", value);
        } else if (value instanceof Long) {
            object.put("type", "long").put("value", value);
        } else if (value instanceof Float) {
            object.put("type", "float").put("value", value);
        } else if (value instanceof String) {
            object.put("type", "string").put("value", value);
        } else if (value instanceof Set) {
            object.put("type", "set").put("value", new JSONArray((Set<?>) value));
        } else {
            throw new JSONException("Unsupported preference type");
        }

        return object;
    }

    private static Object decode(JSONObject object) throws JSONException {
        switch (object.getString("type")) {
            case "boolean":
                return object.getBoolean("value");
            case "int":
                return object.getInt("value");
            case "long":
                return object.getLong("value");
            case "float":
                return (float) object.getDouble("value");
            case "string":
                return object.getString("value");
            case "set":
                JSONArray array = object.getJSONArray("value");
                Set<String> set = new HashSet<>();

                for (int index = 0; index < array.length(); index++) {
                    set.add(array.getString(index));
                }

                return set;
            default:
                throw new JSONException("Unknown type");
        }
    }
}
