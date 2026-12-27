/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.debugger;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.Assert.*;

public class StepViewTest {
    private final long[] registers = {1, 2, 3};
    private Object mode = "idle";

    @Test
    public void rowsShowEncodingFieldsAndAccesses() {
        StepView.Recorder recorder = byteRecorder();
        recorder.before();
        registers[0] = 9;
        mode = "busy";
        recorder.access(0x1234, 0xAB, true);
        recorder.access(0x10, 1, false);
        StepView view = recorder.after(7, true, "MVI A,9", "3E 09");

        assertEquals("MVI A,9", view.summary);
        assertEquals(OptionalInt.of(7), view.programLocation);
        assertEquals(List.of(
                "Instruction|Encoding||3E 09|false|null|false",
                "State|A|1|9|true|null|false",
                "State|B|2|2|false|null|false",
                "State|C|3|3|false|null|false",
                "State|BC|515|515|false|null|false",
                "State|MODE|idle|busy|true|null|false",
                "Memory|Write @1234||171|true|test/write/4660|true",
                "Memory|Read @0010||1|false|test/write/16|false"), rows(view));
        assertThrows(UnsupportedOperationException.class, () -> view.rows.clear());
    }

    @Test
    public void hasWriteMatchesOnlyWrittenTagsOfTheSameMachine() {
        StepView.Recorder recorder = byteRecorder();
        recorder.before();
        recorder.access(0x1234, 1, true);
        recorder.access(0x10, 1, false);
        StepView view = recorder.after(7, true, "x", "");

        assertTrue(view.hasWrite("test/write/4660"));
        assertFalse(view.hasWrite("test/write/16"));
        assertFalse(view.hasWrite("test/write/04660"));
        assertFalse(view.hasWrite("other/write/4660"));
        assertFalse(view.hasWrite("test/write/"));
    }

    @Test
    public void wordAndTapeAccessesUseTheirOwnLabels() {
        StepView.Recorder words = new StepView.Recorder("rasp", StepView.AccessFormat.WORD, List.of());
        words.before();
        words.access(12, 70000, true);
        assertEquals("Memory|Write @0012||70000|true|rasp/write/12|true",
                row(words.after(0, true, "STORE 12", "").rows.get(1)));

        StepView.Recorder tapes = new StepView.Recorder("ram", StepView.AccessFormat.TAPE, List.of("input", "output"));
        tapes.before();
        tapes.tapeAccess("output", 3, "empty", "hello", true, true);
        tapes.tapeAccess("input", 0, 5, 5, false, false);
        StepView view = tapes.after(4, true, "WRITE", "");
        assertEquals(List.of(
                "Instruction|Encoding|||false|null|false",
                "Tape|Write output[3]|empty|hello|true|ram/output/write/3|true",
                "Tape|Read input[0]|5|5|false|ram/input/write/0|false"), rows(view));
        assertTrue(view.hasWrite("ram/output/write/3"));
        assertThrows(IllegalArgumentException.class, () -> tapes.tapeAccess("missing", 0, 1, 1, false, false));
    }

    @Test
    public void unlocatedStepsHaveNoProgramLocation() {
        StepView.Recorder recorder = byteRecorder();
        recorder.before();
        assertEquals(OptionalInt.empty(), recorder.after(7, false, "NMI", "").programLocation);
    }

    @Test
    public void writtenStepsReadBackWithTheSameRows() throws IOException {
        StepView.Recorder recorder = byteRecorder();
        recorder.before();
        mode = 42L;
        recorder.access(0xFFFF, 0xFF, true);
        StepView view = recorder.after(7, true, "jump", "C3");

        ByteBuffer bytes = ByteBuffer.allocate(view.encodedSize());
        view.write(bytes);
        assertFalse(bytes.hasRemaining());
        StepView copy = StepView.read(view.summary, view.programLocation,
                new DataInputStream(new ByteArrayInputStream(bytes.array())));

        assertEquals(rows(view), rows(copy));
        assertEquals(view.foldKey, copy.foldKey);
        assertTrue(copy.hasWrite("test/write/65535"));
    }

    @Test
    public void corruptDataIsRejected() {
        byte[] garbage = {0, 0, 0, 1, 7};
        assertThrows(IOException.class, () -> StepView.read("x", OptionalInt.empty(),
                new DataInputStream(new ByteArrayInputStream(garbage))));
    }

    private StepView.Recorder byteRecorder() {
        StepView.Recorder recorder = new StepView.Recorder("test", StepView.AccessFormat.BYTE, List.of());
        recorder.register("A", 1, () -> registers[0]);
        recorder.register("B", 1, () -> registers[1]);
        recorder.register("C", 1, () -> registers[2]);
        recorder.registerPair("BC", "B", "C");
        recorder.inspect("MODE", () -> mode);
        return recorder;
    }

    private static List<String> rows(StepView view) {
        List<String> rows = new ArrayList<>();
        for (StepView.Row row : view.rows) rows.add(row(row));
        return rows;
    }

    private static String row(StepView.Row row) {
        return String.join("|", row.group, row.label, row.before, row.after, String.valueOf(row.changed),
                String.valueOf(row.tag), String.valueOf(row.write));
    }
}
