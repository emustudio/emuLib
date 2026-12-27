package net.emustudio.emulib.plugin.debugger;

import net.emustudio.emulib.plugin.cpu.DecodedInstruction;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class BlockTest {
    private static final DecodedInstruction FIRST = DecodedInstruction.of(7, 1, "first", "01");
    private static final DecodedInstruction LAST = DecodedInstruction.of(8, 1, "last", "02");
    private static final Debugging.Block.Transition FINAL = new Debugging.Block.Transition(8, 100);

    @Test public void factsAreDefensivelyCopiedAndUnmodifiable() {
        List<DecodedInstruction> instructions = new ArrayList<>(List.of(FIRST, LAST));
        List<Debugging.Block.Transition> transitions = new ArrayList<>(List.of(new Debugging.Block.Transition(7, 8), FINAL));
        Debugging.Block block = new Debugging.Block(instructions, transitions, 8, 100);
        instructions.clear();
        transitions.clear();

        assertEquals(List.of(FIRST, LAST), block.instructions());
        assertEquals(List.of(new Debugging.Block.Transition(7, 8), FINAL), block.transitions());
        assertEquals(8, block.lastAddress());
        assertEquals(100, block.nextAddress());
        assertThrows(UnsupportedOperationException.class, () -> block.instructions().clear());
        assertThrows(UnsupportedOperationException.class, () -> block.transitions().clear());
    }

    @Test public void finalInstructionNeedNotBeLastInTheSuppliedFactsList() {
        Debugging.Block block = new Debugging.Block(List.of(LAST, FIRST), List.of(FINAL), 8, 100);

        assertSame(LAST, block.instructions().get(0));
        assertEquals(8, block.lastAddress());
        assertEquals(List.of(FINAL), block.transitions());
    }

    @Test public void emptyInstructionsOrMissingFinalInstructionAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Debugging.Block(List.of(), List.of(), 8, 100));
        assertThrows(IllegalArgumentException.class, () -> new Debugging.Block(List.of(FIRST), List.of(FINAL), 8, 100));
    }

    @Test public void missingFinalTransitionOrUnknownTransitionSourceAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Debugging.Block(List.of(FIRST, LAST), List.of(new Debugging.Block.Transition(7, 8)), 8, 100));
        assertThrows(IllegalArgumentException.class,
                () -> new Debugging.Block(List.of(FIRST, LAST), List.of(new Debugging.Block.Transition(99, 8), FINAL), 8, 100));
    }

    @Test public void transitionValuesCompareByBothEndpoints() {
        Debugging.Block.Transition transition = new Debugging.Block.Transition(7, 8);

        assertEquals(7, transition.from());
        assertEquals(8, transition.to());
        assertEquals(transition, new Debugging.Block.Transition(7, 8));
        assertEquals(transition.hashCode(), new Debugging.Block.Transition(7, 8).hashCode());
        assertNotEquals(transition, new Debugging.Block.Transition(8, 7));
        assertNotEquals(transition, null);
    }
}
