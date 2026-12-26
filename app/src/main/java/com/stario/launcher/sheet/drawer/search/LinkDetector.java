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

package com.stario.launcher.sheet.drawer.search;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognises web addresses typed into search.
 */
public class LinkDetector {
    private static final Pattern LINK = Pattern.compile(
            "(?i)(https?://)?" +
                    "(localhost|(?:\\d{1,3}\\.){3}\\d{1,3}|(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,24})" +
                    "(:\\d{1,5})?" +
                    "([/?#]\\S*)?");

    /**
     * @return the address with a scheme, or {@code null} if the text isn't one
     */
    public static String toUrl(String text) {
        if (text == null) {
            return null;
        }

        String trimmed = text.trim();
        Matcher matcher = LINK.matcher(trimmed);

        if (!matcher.matches()) {
            return null;
        }

        if (matcher.group(1) != null) {
            return trimmed;
        }

        String host = matcher.group(2);
        // local addresses rarely have certificates
        boolean local = host.equalsIgnoreCase("localhost") || Character.isDigit(host.charAt(host.length() - 1));

        return (local ? "http://" : "https://") + trimmed;
    }
}
