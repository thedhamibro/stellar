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

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * Evaluates + - * / ^ % and brackets typed into search.
 */
public class Calculator {
    private final String input;
    private int position;
    private int operations;
    private int depth;

    private Calculator(String input) {
        this.input = input;
    }

    /**
     * @return the formatted result, or {@code null} if the text isn't a calculation
     */
    public static String evaluate(String text) {
        if (text == null || text.length() > 100) {
            return null;
        }

        Calculator calculator = new Calculator(text.replace(" ", "")
                .replace('x', '*').replace('X', '*')
                .replace('\u00d7', '*').replace('\u00f7', '/'));

        try {
            double value = calculator.sum();

            // a lone number is not a calculation
            if (calculator.position != calculator.input.length() || calculator.operations == 0 ||
                    Double.isNaN(value) || Double.isInfinite(value)) {
                return null;
            }

            BigDecimal result = BigDecimal.valueOf(value).round(new MathContext(12));

            if (result.signum() == 0) {
                return "0";
            }

            result = result.stripTrailingZeros();

            return Math.abs(result.scale()) > 20 ? result.toString() : result.toPlainString();
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private double sum() {
        double value = product();

        while (true) {
            if (take('+')) {
                value += product();
            } else if (take('-')) {
                value -= product();
            } else {
                return value;
            }

            operations++;
        }
    }

    private double product() {
        double value = signed();

        while (true) {
            if (take('*')) {
                value *= signed();
            } else if (take('/')) {
                value /= signed();
            } else {
                return value;
            }

            operations++;
        }
    }

    private double signed() {
        if (++depth > 50) {
            throw new IllegalArgumentException("Too deep");
        }

        double value;

        if (take('-')) {
            value = -signed();
        } else if (take('+')) {
            value = signed();
        } else {
            value = percent();

            if (take('^')) {
                value = Math.pow(value, signed());
                operations++;
            }
        }

        depth--;

        return value;
    }

    private double percent() {
        double value = atom();

        while (take('%')) {
            value /= 100;
            operations++;
        }

        return value;
    }

    private double atom() {
        if (take('(')) {
            double value = sum();

            if (!take(')')) {
                throw new IllegalArgumentException("Unclosed bracket");
            }

            return value;
        }

        int start = position;

        while (position < input.length() &&
                (Character.isDigit(input.charAt(position)) || input.charAt(position) == '.')) {
            position++;
        }

        // throws NumberFormatException for "" or "1.2.3"
        return Double.parseDouble(input.substring(start, position));
    }

    private boolean take(char expected) {
        if (position < input.length() && input.charAt(position) == expected) {
            position++;

            return true;
        }

        return false;
    }
}
