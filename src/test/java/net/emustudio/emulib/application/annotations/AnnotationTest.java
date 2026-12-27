/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.annotations;

import net.emustudio.emulib.plugin.compiler.SourceCodePosition;
import org.junit.Test;

import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;

public class AnnotationTest {

    @Test
    public void testAnnotationOfPlugin() {
        SourceCodePosition source = new SourceCodePosition(Path.of("a.asm"), 1, 0);
        Annotation annotation = Annotation.ofPlugin(3, 0x10, 0x12, Annotations.Kind.SOURCE, "mov a, b", source);

        assertEquals(OptionalLong.of(3), annotation.getPluginId());
        assertEquals(0x10, annotation.getStart());
        assertEquals(0x12, annotation.getEnd());
        assertEquals(Annotations.Kind.SOURCE, annotation.getKind());
        assertEquals("mov a, b", annotation.getText());
        assertEquals(Optional.of(source), annotation.getSource());
    }

    @Test
    public void testAnnotationOfUser() {
        Annotation annotation = Annotation.ofUser(0, 1, Annotations.Kind.BREAKPOINT, "");

        assertEquals(OptionalLong.empty(), annotation.getPluginId());
        assertEquals(Optional.empty(), annotation.getSource());
    }

    @Test
    public void testUserCannotAddLabelsAndSourceCode() {
        assertThrows(IllegalArgumentException.class, () -> Annotation.ofUser(0, 1, Annotations.Kind.LABEL, "a"));
        assertThrows(IllegalArgumentException.class, () -> Annotation.ofUser(0, 1, Annotations.Kind.SOURCE, "a"));
    }

    @Test
    public void testInvalidRange() {
        assertThrows(IllegalArgumentException.class, () -> Annotation.ofUser(-1, 1, Annotations.Kind.COMMENT, "a"));
        assertThrows(IllegalArgumentException.class, () -> Annotation.ofUser(1, 1, Annotations.Kind.COMMENT, "a"));
    }

    @Test
    public void testAnnotationsWithTheSameContentAreDifferent() {
        assertNotEquals(Annotation.ofUser(0, 1, Annotations.Kind.COMMENT, "a"),
                Annotation.ofUser(0, 1, Annotations.Kind.COMMENT, "a"));
    }
}
