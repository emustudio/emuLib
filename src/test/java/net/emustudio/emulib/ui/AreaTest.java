/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class AreaTest {

    @Test
    public void circleIsAroundItsCenter() {
        Area area = Area.circle(100, 50, 20);
        assertTrue(area.isCircle());
        assertEquals(80, area.getX());
        assertEquals(30, area.getY());
        assertEquals(40, area.getWidth());
        assertEquals(40, area.getHeight());
    }

    @Test
    public void circleDiffersFromRectangleAroundIt() {
        Area rectangle = Area.rectangle(80, 30, 40, 40);
        assertFalse(rectangle.isCircle());
        assertNotEquals(rectangle, Area.circle(100, 50, 20));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rectangleWithoutWidthIsRefused() {
        Area.rectangle(0, 0, 0, 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rectangleWithoutHeightIsRefused() {
        Area.rectangle(0, 0, 1, 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void circleWithoutRadiusIsRefused() {
        Area.circle(0, 0, 0);
    }
}
