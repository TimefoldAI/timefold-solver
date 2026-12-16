package ai.timefold.solver.core.impl.bavet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import ai.timefold.solver.core.impl.bavet.common.AbstractRootNode;
import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;
import ai.timefold.solver.core.impl.bavet.uni.ForEachUnfilteredUniNode;

import org.junit.jupiter.api.Test;

class ClassPlanTest {

    private static final Object FACT = new Object();

    private final List<FactHandle<Object>> dirtyHandleList = new ArrayList<>();

    @Test
    void ofPicksTheDeferredPlanOnlyWithForEachNodes() {
        assertThat(ClassPlan.of(Object.class, List.of(node()), true)).isInstanceOf(DeferredClassPlan.class);
        assertThat(ClassPlan.of(Object.class, List.of(node()), false)).isInstanceOf(ImmediateClassPlan.class);
        assertThat(ClassPlan.of(Object.class, List.of(), true)).isInstanceOf(ImmediateClassPlan.class);
    }

    @Test
    void immediateUpdatePassesTheLatestTuple() {
        var node = node();
        var inserted = tuple();
        var updated = tuple();
        when(node.insert(FACT)).thenReturn(inserted);
        when(node.update(FACT, inserted)).thenReturn(updated);
        var plan = ClassPlan.of(Object.class, List.of(node), false);
        plan.insert(FACT);
        plan.update(FACT, dirtyHandleList);
        plan.retract(FACT);
        verify(node).retract(FACT, updated);
        assertThat(dirtyHandleList).isEmpty();
    }

    @Test
    void immediateKeepsAMissingTupleAsNull() {
        var node = node(); // Returns null tuples.
        var plan = ClassPlan.of(Object.class, List.of(node), false);
        plan.insert(FACT);
        plan.update(FACT, dirtyHandleList);
        plan.retract(FACT);
        verify(node).update(FACT, null);
        verify(node).retract(FACT, null);
    }

    @Test
    void deferredUpdateQueuesTheHandleOnce() {
        var node = node();
        var plan = ClassPlan.of(Object.class, List.of(node), true);
        plan.insert(FACT);
        plan.update(FACT, dirtyHandleList);
        plan.update(FACT, dirtyHandleList);
        assertThat(dirtyHandleList).hasSize(1);
        verify(node, never()).update(any(), any());
    }

    @Test
    void deferredDuplicateInsertFailsBeforeTheNodes() {
        var node = node();
        var plan = ClassPlan.of(Object.class, List.of(node), true);
        plan.insert(FACT);
        assertThatThrownBy(() -> plan.insert(FACT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already inserted");
        verify(node, times(1)).insert(FACT);
    }

    @Test
    void unknownFactReachesTheNodesWithoutTuple() {
        for (var deferred : List.of(false, true)) {
            var node = node();
            var plan = ClassPlan.of(Object.class, List.of(node), deferred);
            plan.update(FACT, dirtyHandleList);
            dirtyHandleList.forEach(FactHandle::flush);
            dirtyHandleList.clear();
            verify(node).update(FACT, null);
            plan.retract(FACT);
            verify(node).retract(FACT, null);
        }
    }

    @Test
    void withoutInactiveNodesKeepsTheTuplesOfTheKeptNodes() {
        for (var deferred : List.of(false, true)) {
            var dropped = node();
            var kept = node();
            var keptTuple = tuple();
            when(kept.insert(FACT)).thenReturn(keptTuple);
            var plan = ClassPlan.of(Object.class, List.of(dropped, kept), deferred);
            plan.insert(FACT);
            var keptPlan = plan.withoutInactiveNodes(Set.<AbstractRootNode<?>> of(kept)::contains);
            assertThat(keptPlan).isInstanceOf(plan.getClass());
            keptPlan.retract(FACT);
            verify(kept).retract(FACT, keptTuple);
            verify(dropped, never()).retract(any(), any());
        }
    }

    @SuppressWarnings("unchecked")
    private static ForEachUnfilteredUniNode<Object> node() {
        return mock(ForEachUnfilteredUniNode.class);
    }

    private static UniTuple<Object> tuple() {
        return UniTuple.of(FACT, 0);
    }

}
