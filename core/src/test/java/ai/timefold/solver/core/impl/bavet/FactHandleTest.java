package ai.timefold.solver.core.impl.bavet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;
import ai.timefold.solver.core.impl.bavet.uni.AbstractForEachUniNode;
import ai.timefold.solver.core.impl.bavet.uni.ForEachUnfilteredUniNode;

import org.junit.jupiter.api.Test;

class FactHandleTest {

    private static final Object FACT = new Object();

    @Test
    void markDirtyIsTrueOnlyOnceBeforeFlush() {
        var handle = inserted(nodes(node()));
        assertThat(handle.markDirty()).isTrue();
        assertThat(handle.markDirty()).isFalse();
        handle.flush();
        assertThat(handle.markDirty()).isTrue();
    }

    @Test
    void flushPassesTheLatestTuple() {
        var node = node();
        var inserted = tuple();
        var updated = tuple();
        when(node.insertFact(FACT)).thenReturn(inserted);
        when(node.updateFact(FACT, inserted)).thenReturn(updated);
        var handle = inserted(nodes(node));
        handle.flush();
        handle.flush();
        verify(node).updateFact(FACT, inserted);
        verify(node).updateFact(FACT, updated);
    }

    @Test
    void retractPassesTheTupleAndStopsLaterFlushes() {
        var node = node();
        var inserted = tuple();
        when(node.insertFact(FACT)).thenReturn(inserted);
        var handle = inserted(nodes(node));
        handle.markDirty();
        handle.retract();
        handle.flush();
        verify(node).retractFact(FACT, inserted);
        verify(node, never()).updateFact(any(), any());
        assertThat(handle.markDirty()).isTrue();
    }

    @Test
    void retargetKeepsTheTuplesOfTheKeptNodes() {
        var dropped = node();
        var kept = node();
        var keptTuple = tuple();
        when(kept.insertFact(FACT)).thenReturn(keptTuple);
        var handle = inserted(nodes(dropped, kept));
        handle.retarget(nodes(kept), List.of(1));
        handle.flush();
        verify(kept).updateFact(FACT, keptTuple);
        verify(dropped, never()).updateFact(any(), any());
    }

    private static FactHandle<Object> inserted(AbstractForEachUniNode<Object>[] nodes) {
        var handle = new FactHandle<>(FACT, nodes);
        handle.insert();
        return handle;
    }

    @SuppressWarnings("unchecked")
    private static ForEachUnfilteredUniNode<Object> node() {
        return mock(ForEachUnfilteredUniNode.class);
    }

    private static UniTuple<Object> tuple() {
        return UniTuple.of(FACT, 0);
    }

    @SuppressWarnings("unchecked")
    @SafeVarargs
    private static AbstractForEachUniNode<Object>[] nodes(AbstractForEachUniNode<Object>... nodes) {
        return nodes;
    }

}
