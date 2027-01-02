package ai.timefold.solver.core.impl.domain.variable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.ShadowVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.inverserelation.InverseRelationShadowVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.nextprev.NextElementShadowVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.nextprev.PreviousElementShadowVariableDescriptor;
import ai.timefold.solver.core.impl.score.director.InnerScoreDirector;
import ai.timefold.solver.core.impl.score.director.ValueRangeManager;
import ai.timefold.solver.core.preview.api.domain.metamodel.ElementPosition;
import ai.timefold.solver.core.testdomain.cascade.single.TestdataSingleCascadingEntity;
import ai.timefold.solver.core.testdomain.cascade.single.TestdataSingleCascadingSolution;
import ai.timefold.solver.core.testdomain.cascade.single.TestdataSingleCascadingValue;
import ai.timefold.solver.core.testdomain.list.TestdataListEntity;
import ai.timefold.solver.core.testdomain.list.TestdataListSolution;
import ai.timefold.solver.core.testdomain.list.TestdataListValue;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListEntity;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListSolution;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListValue;
import ai.timefold.solver.core.testdomain.shadow.simple_list.TestdataDeclarativeSimpleListEntity;
import ai.timefold.solver.core.testdomain.shadow.simple_list.TestdataDeclarativeSimpleListSolution;
import ai.timefold.solver.core.testdomain.shadow.simple_list.TestdataDeclarativeSimpleListValue;
import ai.timefold.solver.core.testdomain.shadow.simple_list_next.TestdataDeclarativeSimpleNextListEntity;
import ai.timefold.solver.core.testdomain.shadow.simple_list_next.TestdataDeclarativeSimpleNextListSolution;
import ai.timefold.solver.core.testdomain.shadow.simple_list_next.TestdataDeclarativeSimpleNextListValue;

import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;

/**
 * After each list change, every position and externalized list shadow must match the lists.
 * Each domain externalizes a different set of shadow variables.
 */
class ListVariableStateNeighborCheckTest {

    private static final int SIZE = 10;

    @SuppressWarnings({ "unchecked", "rawtypes" })
    static Stream<Domain> domains() {
        return Stream.of(
                new Domain("index, inverse, previous and next", (SolutionDescriptor) TestdataAllowsUnassignedValuesListSolution
                        .buildSolutionDescriptor(), i -> new TestdataAllowsUnassignedValuesListValue("v" + i),
                        TestdataAllowsUnassignedValuesListEntity::new, (entities, values) -> {
                            var solution = new TestdataAllowsUnassignedValuesListSolution();
                            solution.setEntityList((List) entities);
                            solution.setValueList((List) values);
                            return solution;
                        }),
                new Domain("inverse, previous and next",
                        (SolutionDescriptor) TestdataSingleCascadingSolution.buildSolutionDescriptor(),
                        TestdataSingleCascadingValue::new, TestdataSingleCascadingEntity::new, (entities, values) -> {
                            var solution = new TestdataSingleCascadingSolution();
                            solution.setEntityList((List) entities);
                            solution.setValueList((List) values);
                            return solution;
                        }),
                new Domain("inverse and previous",
                        (SolutionDescriptor) TestdataDeclarativeSimpleListSolution.buildSolutionDescriptor(),
                        i -> new TestdataDeclarativeSimpleListValue("v" + i, i, 1),
                        code -> new TestdataDeclarativeSimpleListEntity(code, 0, 0), (entities, values) -> {
                            var solution = new TestdataDeclarativeSimpleListSolution();
                            solution.setEntityList((List) entities);
                            solution.setValueList((List) values);
                            return solution;
                        }),
                new Domain("index and inverse", (SolutionDescriptor) TestdataListSolution.buildSolutionDescriptor(),
                        i -> new TestdataListValue("v" + i), code -> new TestdataListEntity(code), (entities, values) -> {
                            var solution = new TestdataListSolution();
                            solution.setEntityList((List) entities);
                            solution.setValueList((List) values);
                            return solution;
                        }),
                new Domain("inverse and next",
                        (SolutionDescriptor) TestdataDeclarativeSimpleNextListSolution.buildSolutionDescriptor(),
                        i -> new TestdataDeclarativeSimpleNextListValue("v" + i, 1),
                        code -> new TestdataDeclarativeSimpleNextListEntity(code, 0, 0), (entities, values) -> {
                            var solution = new TestdataDeclarativeSimpleNextListSolution();
                            solution.setEntityList((List) entities);
                            solution.setValueList((List) values);
                            return solution;
                        }));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void shiftForward(Domain domain) {
        var world = new World(domain);
        var list = world.list(world.a);
        world.change(world.a, 2, 8, () -> list.add(7, list.remove(2)));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void shiftBackward(Domain domain) {
        var world = new World(domain);
        var list = world.list(world.a);
        world.change(world.a, 1, 9, () -> list.add(1, list.remove(8)));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void swapWithinList(Domain domain) {
        var world = new World(domain);
        world.change(world.a, 1, 8, () -> Collections.swap(world.list(world.a), 1, 7));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void subListMove(Domain domain) {
        var world = new World(domain);
        var list = world.list(world.a);
        world.change(world.a, 1, 8, () -> {
            var moved = new ArrayList<>(list.subList(1, 4));
            list.subList(1, 4).clear();
            list.addAll(5, moved);
        });
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void reversalReportedToTheEndOfTheList(Domain domain) {
        var world = new World(domain);
        world.change(world.a, 2, SIZE, () -> Collections.reverse(world.list(world.a).subList(2, 6)));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void reversal(Domain domain) {
        var world = new World(domain);
        world.change(world.a, 2, 6, () -> Collections.reverse(world.list(world.a).subList(2, 6)));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void moveBetweenEntities(Domain domain) {
        var world = new World(domain);
        var value = world.list(world.a).get(3);
        world.change(world.a, 3, 4, 3, () -> world.list(world.a).remove(3));
        world.change(world.b, 1, 1, 2, () -> world.list(world.b).add(1, value));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void assignAndUnassign(Domain domain) {
        var world = new World(domain);
        var unassigned = world.values.get(SIZE + 3);
        world.change(world.a, 4, 4, 5, () -> world.list(world.a).add(4, unassigned));
        world.assertConsistent();
        var removed = world.list(world.a).get(6);
        world.change(world.a, 6, 7, 6, () -> world.list(world.a).remove(6));
        world.state.afterListElementUnassigned(world.scoreDirector, removed);
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void shortRangeEndsTheLoopEarly(Domain domain) {
        var world = new World(domain);
        world.change(world.a, 3, 5, () -> Collections.swap(world.list(world.a), 3, 4));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void unchangedRange(Domain domain) {
        var world = new World(domain);
        world.change(world.a, 0, SIZE, () -> {
        });
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void randomChangesWithUndo(Domain domain) {
        var world = new World(domain);
        var random = new Random(37);
        for (var step = 0; step < 2_000; step++) {
            var list = world.list(world.a);
            var i = random.nextInt(list.size());
            var j = random.nextInt(list.size());
            if (i == j) {
                continue;
            }
            var from = Math.min(i, j);
            var to = Math.max(i, j) + 1;
            var before = new ArrayList<>(list);
            var kind = random.nextInt(3);
            var reportedTo = random.nextBoolean() ? to : list.size();
            world.change(world.a, from, reportedTo, () -> {
                switch (kind) {
                    case 0 -> list.add(j, list.remove(i));
                    case 1 -> Collections.swap(list, i, j);
                    default -> Collections.reverse(list.subList(from, to));
                }
            });
            world.assertConsistent();
            if (random.nextBoolean()) { // Undo, as the recording score director does.
                world.change(world.a, from, reportedTo, () -> {
                    list.clear();
                    list.addAll(before);
                });
                world.assertConsistent();
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void reversedSubListFromOtherEntityAfterShiftedElement(Domain domain) {
        // The inserted elements come from another entity, so they have no shift; they are neighbours of each other.
        var world = new World(domain);
        var listB = world.list(world.b);
        var moved = new ArrayList<>(listB.subList(1, 3));
        world.change(world.b, 1, 3, 1, () -> listB.subList(1, 3).clear());
        Collections.reverse(moved);
        world.change(world.a, 1, 1, 3, () -> world.list(world.a).addAll(1, moved));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void severalAssignedElementsInARow(Domain domain) {
        var world = new World(domain);
        var listB = world.list(world.b);
        var unassigned = new ArrayList<>(listB.subList(0, 2));
        world.change(world.b, 0, 2, 0, () -> listB.subList(0, 2).clear());
        unassigned.forEach(value -> world.state.afterListElementUnassigned(world.scoreDirector, value));
        world.assertConsistent();
        unassigned.add(world.values.get(SIZE + 3));
        world.change(world.a, 2, 2, 5, () -> world.list(world.a).addAll(2, unassigned));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void randomChangesBetweenEntities(Domain domain) {
        var world = new World(domain);
        var random = new Random(41);
        for (var step = 0; step < 2_000; step++) {
            var source = random.nextBoolean() ? world.a : world.b;
            var target = source == world.a ? world.b : world.a;
            var sourceList = world.list(source);
            var targetList = world.list(target);
            if (sourceList.isEmpty()) {
                continue;
            }
            var count = 1 + random.nextInt(Math.min(3, sourceList.size()));
            var sourceIndex = random.nextInt(sourceList.size() - count + 1);
            var targetIndex = random.nextInt(targetList.size() + 1);
            var moved = new ArrayList<>(sourceList.subList(sourceIndex, sourceIndex + count));
            world.change(source, sourceIndex, sourceIndex + count, sourceIndex,
                    () -> sourceList.subList(sourceIndex, sourceIndex + count).clear());
            if (random.nextBoolean()) {
                Collections.reverse(moved);
            }
            world.change(target, targetIndex, targetIndex, targetIndex + count, () -> targetList.addAll(targetIndex, moved));
            world.assertConsistent();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void removalOfTheLastElement(Domain domain) {
        var world = new World(domain);
        var list = world.list(world.a);
        var last = list.get(SIZE - 1);
        world.change(world.a, SIZE - 1, SIZE, SIZE - 1, () -> list.remove(SIZE - 1));
        world.state.afterListElementUnassigned(world.scoreDirector, last);
        world.assertConsistent();
        var listB = world.list(world.b);
        var removed = new ArrayList<>(listB);
        world.change(world.b, 0, 3, 0, listB::clear);
        removed.forEach(value -> world.state.afterListElementUnassigned(world.scoreDirector, value));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void elementsPastTheStopAreNotRead(Domain domain) {
        var world = new World(domain);
        var list = world.list(world.a);
        world.clearInvocations();
        world.change(world.a, 3, 5, () -> Collections.swap(list, 3, 4));
        // The loop stops at index 5 or 6, so nothing from index 7 on is read.
        for (var index = 7; index < SIZE; index++) {
            var value = list.get(index);
            for (var shadow : world.spies) {
                verify(shadow, never()).getValue(value);
            }
        }
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void elementTakenOutAndPutBackInTwoChanges(Domain domain) {
        // Between the two changes, x is in no list, so its stored position is stale.
        var world = new World(domain);
        var list = world.list(world.a);
        var x = list.get(1);
        world.change(world.a, 1, 2, 1, () -> list.remove(1));
        world.change(world.a, 2, 2, 3, () -> list.add(2, x));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void elementsTakenOutInSeparateChangesAndPutBackTogether(Domain domain) {
        // x and y were not neighbours, but their stored positions look as if they were.
        var world = new World(domain);
        var listB = world.list(world.b);
        var x = listB.get(0);
        var y = listB.get(2);
        world.change(world.b, 0, 1, 0, () -> listB.remove(0));
        world.change(world.b, 1, 2, 1, () -> listB.remove(1));
        world.change(world.a, 2, 2, 4, () -> world.list(world.a).addAll(2, List.of(x, y)));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void interleavedChangesWhileAnElementIsInTransit(Domain domain) {
        // A swap between entities opens both pairs before it closes either; x waits in transit meanwhile.
        var world = new World(domain);
        var list = world.list(world.a);
        var x = list.get(1);
        world.change(world.a, 1, 2, 1, () -> list.remove(1));
        world.swapBetween(world.b, 2, world.a, 1);
        world.change(world.a, 2, 2, 3, () -> list.add(2, x));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void unassignInsideAnOpenChangeWhileAnElementIsInTransit(Domain domain) {
        var world = new World(domain);
        var list = world.list(world.a);
        var x = list.get(1);
        world.change(world.a, 1, 2, 1, () -> list.remove(1));
        var y = list.get(1);
        // As ruin-and-recreate does: the unassign event comes before the after event of its change.
        world.change(world.a, 1, 2, 2, () -> {
            list.set(1, x);
            world.state.afterListElementUnassigned(world.scoreDirector, y);
        });
        world.assertConsistent();
    }

    static Stream<Arguments> domainsAndOrders() {
        return domains().flatMap(domain -> Stream.of(Arguments.of(domain, true), Arguments.of(domain, false)));
    }

    @ParameterizedTest(name = "{0}, source first {1}")
    @MethodSource("domainsAndOrders")
    void sourceOfAnElementInTransitChangesTogetherWithItsDestination(Domain domain, boolean sourceFirst) {
        // x left a in an earlier change; y leaves a now, so their stored positions come from two states of a.
        var world = new World(domain);
        var listA = world.list(world.a);
        var listB = world.list(world.b);
        var x = listA.get(1);
        world.change(world.a, 1, 2, 1, () -> listA.remove(1));
        var y = listA.get(2);
        if (sourceFirst) {
            world.state.beforeListVariableChanged(world.scoreDirector, world.a, 2, 3);
            world.state.beforeListVariableChanged(world.scoreDirector, world.b, 0, 0);
        } else {
            world.state.beforeListVariableChanged(world.scoreDirector, world.b, 0, 0);
            world.state.beforeListVariableChanged(world.scoreDirector, world.a, 2, 3);
        }
        listA.remove(2);
        listB.addAll(0, List.of(x, y));
        if (sourceFirst) {
            world.state.afterListVariableChanged(world.scoreDirector, world.a, 2, 2);
            world.state.afterListVariableChanged(world.scoreDirector, world.b, 0, 2);
        } else {
            world.state.afterListVariableChanged(world.scoreDirector, world.b, 0, 2);
            world.state.afterListVariableChanged(world.scoreDirector, world.a, 2, 2);
        }
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void unassignBeforeItsChangeWhileAnElementIsInTransit(Domain domain) {
        // As the sublist unassign move does: the unassign event comes before the change that removes the element.
        var world = new World(domain);
        var listA = world.list(world.a);
        var listB = world.list(world.b);
        var x = listA.get(1);
        world.change(world.a, 1, 2, 1, () -> listA.remove(1));
        world.state.afterListElementUnassigned(world.scoreDirector, listB.get(0));
        world.change(world.b, 0, 1, 0, () -> listB.remove(0));
        world.change(world.a, 1, 1, 2, () -> listA.add(1, x));
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void elementsLeaveInTwoChangesWhileTheirDestinationIsOpen(Domain domain) {
        // x and y were not neighbours; they leave a one after the other while the change of b is open.
        var world = new World(domain);
        var listA = world.list(world.a);
        var listB = world.list(world.b);
        var x = listA.get(4);
        var y = listA.get(6);
        world.state.beforeListVariableChanged(world.scoreDirector, world.b, 1, 1);
        world.change(world.a, 4, 5, 4, () -> listA.remove(4));
        world.change(world.a, 5, 6, 5, () -> listA.remove(5));
        listB.addAll(1, List.of(x, y));
        world.state.afterListVariableChanged(world.scoreDirector, world.b, 1, 3);
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void unassignInsideAnOpenChangeBeforeTheListChanges(Domain domain) {
        var world = new World(domain);
        var list = world.list(world.a);
        var x = list.get(3);
        world.change(world.a, 3, 4, 3, () -> {
            world.state.afterListElementUnassigned(world.scoreDirector, x);
            list.remove(3);
        });
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void elementsAfterTheChangeDoNotCheckTheirNeighbours(Domain domain) {
        // They all shift, but keep their order, so only the first of them gets a new previous element.
        var world = new World(domain);
        assumeTrue(!world.neighbourShadows.isEmpty(), "No previous or next shadow to check.");
        var list = world.list(world.a);
        world.clearInvocations();
        world.change(world.a, 0, 0, 1, () -> list.add(0, world.values.get(SIZE + 3)));
        for (var index = 2; index < list.size(); index++) {
            for (var shadow : world.neighbourShadows) {
                verify(shadow, never()).getValue(list.get(index));
            }
        }
        world.assertConsistent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("domains")
    void changeOfTheWholeListRepairsNeighbourShadows(Domain domain) {
        // The assertion modes find wrong shadows by sending a change of every whole list, as here.
        var world = new World(domain);
        var neighbourShadows = world.externalized.stream()
                .filter(shadow -> shadow instanceof PreviousElementShadowVariableDescriptor<Object>
                        || shadow instanceof NextElementShadowVariableDescriptor<Object>)
                .toList();
        assumeTrue(!neighbourShadows.isEmpty(), "No previous or next shadow to break.");
        var list = world.list(world.a);
        for (var shadow : neighbourShadows) {
            shadow.setValue(list.get(4), list.get(8));
        }
        world.change(world.a, 0, SIZE, () -> {
        });
        world.assertConsistent();
    }

    @NullMarked
    record Domain(String name, SolutionDescriptor<Object> solutionDescriptor, Function<Integer, Object> valueFactory,
            Function<String, Object> entityFactory, BiFunction<List<Object>, List<Object>, Object> solutionFactory) {

        @Override
        public String toString() {
            return name;
        }
    }

    /**
     * Entity "a" holds v0..v9, entity "b" holds v10..v12, and v13 is unassigned.
     */
    private static final class World {

        private final ListVariableDescriptor<Object> listVariableDescriptor;
        private final DefaultListVariableState<Object> state;
        private final InnerScoreDirector<Object, ?> scoreDirector;
        private final List<ShadowVariableDescriptor<Object>> externalized = new ArrayList<>();
        // Spies, to see which elements the state checks.
        private final List<ShadowVariableDescriptor<Object>> neighbourShadows = new ArrayList<>();
        private final List<ShadowVariableDescriptor<Object>> spies = new ArrayList<>();
        private final Consumer<Object> notifier;
        private final Object a;
        private final Object b;
        private final List<Object> values = new ArrayList<>();

        @SuppressWarnings("unchecked")
        World(Domain domain) {
            var solutionDescriptor = domain.solutionDescriptor();
            listVariableDescriptor = solutionDescriptor.getListVariableDescriptor();
            notifier = mock(Consumer.class);
            state = new DefaultListVariableState<>(listVariableDescriptor, notifier);
            externalizeDeclaredShadowVariables();
            for (var i = 0; i < SIZE + 4; i++) {
                values.add(domain.valueFactory().apply(i));
            }
            a = domain.entityFactory().apply("a");
            b = domain.entityFactory().apply("b");
            listVariableDescriptor.setValue(a, new ArrayList<>(values.subList(0, SIZE)));
            listVariableDescriptor.setValue(b, new ArrayList<>(values.subList(SIZE, SIZE + 3)));
            var solution = domain.solutionFactory().apply(new ArrayList<>(List.of(a, b)), values);
            scoreDirector = mock(InnerScoreDirector.class);
            when(scoreDirector.getSolutionDescriptor()).thenReturn(solutionDescriptor);
            when(scoreDirector.getValueRangeManager()).thenReturn(ValueRangeManager.of(solutionDescriptor, solution));
            when(scoreDirector.getWorkingSolution()).thenReturn(solution);
            state.resetWorkingSolution(scoreDirector);
            assertConsistent();
        }

        private void externalizeDeclaredShadowVariables() {
            var valueEntityDescriptor = listVariableDescriptor.getEntityDescriptor().getSolutionDescriptor()
                    .findEntityDescriptor(listVariableDescriptor.getElementType());
            for (var shadow : valueEntityDescriptor.getShadowVariableDescriptors()) {
                switch (shadow) {
                    case IndexShadowVariableDescriptor<Object> d -> {
                        var spy = spy(d);
                        state.externalize(spy);
                        spies.add(spy);
                    }
                    case PreviousElementShadowVariableDescriptor<Object> d -> {
                        var spy = spy(d);
                        state.externalize(spy);
                        neighbourShadows.add(spy);
                        spies.add(spy);
                    }
                    case NextElementShadowVariableDescriptor<Object> d -> {
                        var spy = spy(d);
                        state.externalize(spy);
                        neighbourShadows.add(spy);
                        spies.add(spy);
                    }
                    default -> {
                        continue;
                    }
                }
                externalized.add(shadow);
            }
            var inverse = listVariableDescriptor.getInverseRelationShadowVariableDescriptor();
            if (inverse != null) {
                var spy = spy(inverse);
                state.externalize(spy);
                spies.add(spy);
                externalized.add(inverse);
            }
        }

        /**
         * Forgets the shadow reads and notifications so far, so that a test sees only those of the next change.
         */
        @SuppressWarnings("unchecked")
        void clearInvocations() {
            spies.forEach(Mockito::clearInvocations);
            Mockito.clearInvocations(notifier);
        }

        List<Object> list(Object entity) {
            return listVariableDescriptor.getValue(entity);
        }

        /**
         * Sends the list change events around the change, as the moves do.
         */
        void change(Object entity, int fromIndex, int toIndex, Runnable change) {
            change(entity, fromIndex, toIndex, toIndex, change);
        }

        void change(Object entity, int fromIndex, int oldToIndex, int newToIndex, Runnable change) {
            state.beforeListVariableChanged(scoreDirector, entity, fromIndex, oldToIndex);
            change.run();
            state.afterListVariableChanged(scoreDirector, entity, fromIndex, newToIndex);
        }

        /**
         * Swaps one element of each entity as a swap move does: both before events first, then both after events.
         */
        void swapBetween(Object left, int leftIndex, Object right, int rightIndex) {
            var leftList = list(left);
            var rightList = list(right);
            state.beforeListVariableChanged(scoreDirector, left, leftIndex, leftIndex + 1);
            state.beforeListVariableChanged(scoreDirector, right, rightIndex, rightIndex + 1);
            rightList.set(rightIndex, leftList.set(leftIndex, rightList.get(rightIndex)));
            state.afterListVariableChanged(scoreDirector, left, leftIndex, leftIndex + 1);
            state.afterListVariableChanged(scoreDirector, right, rightIndex, rightIndex + 1);
        }

        void assertConsistent() {
            var assigned = Collections.newSetFromMap(new IdentityHashMap<>());
            for (var entity : List.of(a, b)) {
                var list = list(entity);
                for (var i = 0; i < list.size(); i++) {
                    var value = list.get(i);
                    assigned.add(value);
                    var previous = i == 0 ? null : list.get(i - 1);
                    var next = i == list.size() - 1 ? null : list.get(i + 1);
                    var description = "%s at %s[%d]".formatted(value, entity, i);
                    assertThat(state.getElementPosition(value)).as(description).isEqualTo(ElementPosition.of(entity, i));
                    assertThat(state.getPreviousElement(value)).as(description).isSameAs(previous);
                    assertThat(state.getNextElement(value)).as(description).isSameAs(next);
                    for (var shadow : externalized) {
                        Object expected = switch (shadow) {
                            case IndexShadowVariableDescriptor<Object> ignored -> i;
                            case PreviousElementShadowVariableDescriptor<Object> ignored -> previous;
                            case NextElementShadowVariableDescriptor<Object> ignored -> next;
                            case InverseRelationShadowVariableDescriptor<Object> ignored -> entity;
                            default -> throw new IllegalStateException();
                        };
                        assertThat((Object) shadow.getValue(value)).as(description + " " + shadow).isEqualTo(expected);
                    }
                }
            }
            for (var value : values) {
                if (!assigned.contains(value)) {
                    assertThat(state.isAssigned(value)).as(value.toString()).isFalse();
                    for (var shadow : externalized) {
                        assertThat((Object) shadow.getValue(value)).as(value + " " + shadow).isNull();
                    }
                }
            }
        }
    }

}
