/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import net.jcip.annotations.Immutable;

/**
 * A part of an {@link Image}, in pixels of the picture file. The upper left corner is 0, 0.
 */
@Immutable
public final class Area {
    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final boolean circle;

    private Area(int x, int y, int width, int height, boolean circle) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.circle = circle;
    }

    /**
     * Creates a rectangle.
     *
     * @param x      left edge
     * @param y      upper edge
     * @param width  width, at least 1
     * @param height height, at least 1
     * @return new area
     * @throws IllegalArgumentException if a size is lower than 1
     */
    public static Area rectangle(int x, int y, int width, int height) {
        if (width < 1 || height < 1) {
            throw new IllegalArgumentException("The size must be at least 1 x 1, but it is " + width + " x " + height);
        }
        return new Area(x, y, width, height, false);
    }

    /**
     * Creates a circle.
     *
     * @param x      center
     * @param y      center
     * @param radius radius, at least 1
     * @return new area
     * @throws IllegalArgumentException if the radius is lower than 1
     */
    public static Area circle(int x, int y, int radius) {
        if (radius < 1) {
            throw new IllegalArgumentException("The radius must be at least 1, but it is " + radius);
        }
        return new Area(x - radius, y - radius, 2 * radius, 2 * radius, true);
    }

    /**
     * Returns the left edge.
     *
     * @return left edge
     */
    public int getX() {
        return x;
    }

    /**
     * Returns the upper edge.
     *
     * @return upper edge
     */
    public int getY() {
        return y;
    }

    /**
     * Returns the width. The width of a circle is its diameter.
     *
     * @return width
     */
    public int getWidth() {
        return width;
    }

    /**
     * Returns the height. The height of a circle is its diameter.
     *
     * @return height
     */
    public int getHeight() {
        return height;
    }

    /**
     * Tells whether the area is a circle.
     *
     * @return true for a circle, false for a rectangle
     */
    public boolean isCircle() {
        return circle;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Area)) return false;
        Area that = (Area) o;
        return x == that.x && y == that.y && width == that.width && height == that.height && circle == that.circle;
    }

    @Override
    public int hashCode() {
        return 31 * (31 * (31 * (31 * x + y) + width) + height) + Boolean.hashCode(circle);
    }

    @Override
    public String toString() {
        return (circle ? "circle" : "rectangle") + " at " + x + ", " + y + ", " + width + " x " + height;
    }
}
