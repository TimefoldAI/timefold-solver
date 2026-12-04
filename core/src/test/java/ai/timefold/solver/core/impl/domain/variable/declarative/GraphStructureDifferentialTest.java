package ai.timefold.solver.core.impl.domain.variable.declarative;

import static ai.timefold.solver.core.impl.domain.variable.declarative.DeclarativeShadowVariableAssertions.assertMatchesArbitraryGraph;
import static ai.timefold.solver.core.impl.domain.variable.declarative.DeclarativeShadowVariableAssertions.assertRandomListMovesMatchArbitraryGraph;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.preview.api.move.builtin.Moves;
import ai.timefold.solver.core.preview.api.move.test.MoveTester;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentEntity;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentSolution;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentValue;
import ai.timefold.solver.core.testdomain.shadow.dependency.TestdataDependencyEntity;
import ai.timefold.solver.core.testdomain.shadow.dependency.TestdataDependencySolution;
import ai.timefold.solver.core.testdomain.shadow.dependency.TestdataDependencyValue;
import ai.timefold.solver.core.testdomain.shadow.latest_departure.TestdataLatestDepartureSolution;
import ai.timefold.solver.core.testdomain.shadow.latest_departure.TestdataLatestDepartureVehicle;
import ai.timefold.solver.core.testdomain.shadow.latest_departure.TestdataLatestDepartureVisit;
import ai.timefold.solver.core.testdomain.shadow.mixed_list_chain.TestdataMixedListChainSolution;
import ai.timefold.solver.core.testdomain.shadow.mixed_list_chain.TestdataMixedListChainVehicle;
import ai.timefold.solver.core.testdomain.shadow.mixed_list_chain.TestdataMixedListChainVisit;
import ai.timefold.solver.core.testdomain.shadow.multi_entity_chain.TestdataMultiEntityChainSolution;
import ai.timefold.solver.core.testdomain.shadow.multi_entity_chain.TestdataMultiEntityChainVehicle;
import ai.timefold.solver.core.testdomain.shadow.multi_entity_chain.TestdataMultiEntityChainVisit;
import ai.timefold.solver.core.testdomain.shadow.multi_entity_chain_dynamic.TestdataDynamicMultiEntityChainSolution;
import ai.timefold.solver.core.testdomain.shadow.multi_entity_chain_dynamic.TestdataDynamicMultiEntityChainVehicle;
import ai.timefold.solver.core.testdomain.shadow.multi_entity_chain_dynamic.TestdataDynamicMultiEntityChainVisit;
import ai.timefold.solver.core.testdomain.shadow.multi_entity_chain_next.TestdataMultiEntityChainNextSolution;
import ai.timefold.solver.core.testdomain.shadow.multi_entity_chain_next.TestdataMultiEntityChainNextVehicle;
import ai.timefold.solver.core.testdomain.shadow.multi_entity_chain_next.TestdataMultiEntityChainNextVisit;
import ai.timefold.solver.core.testdomain.shadow.simple_list.TestdataDeclarativeSimpleListEntity;
import ai.timefold.solver.core.testdomain.shadow.simple_list.TestdataDeclarativeSimpleListSolution;
import ai.timefold.solver.core.testdomain.shadow.simple_list.TestdataDeclarativeSimpleListValue;
import ai.timefold.solver.core.testdomain.shadow.simple_list_next.TestdataDeclarativeSimpleNextListEntity;
import ai.timefold.solver.core.testdomain.shadow.simple_list_next.TestdataDeclarativeSimpleNextListSolution;
import ai.timefold.solver.core.testdomain.shadow.simple_list_next.TestdataDeclarativeSimpleNextListValue;
import ai.timefold.solver.core.testutil.PlannerTestUtils;

import org.junit.jupiter.api.Test;

/**
 * The graph structures other than {@link GraphStructure#ARBITRARY} are optimizations,
 * so they must compute the same shadow variables as the arbitrary graph.
 * Unlike {@link ai.timefold.solver.core.config.solver.EnvironmentMode#FULL_ASSERT},
 * which recomputes the shadow variables with the graph under test,
 * these tests compare that graph against the arbitrary graph.
 * <p>
 * Each test uses an existing test domain whose shadow variables select the structure under test:
 * <ul>
 * <li>{@link GraphStructure#SINGLE_DIRECTIONAL_PARENT}: {@code simple_list} (previous)
 * and {@code simple_list_next} (next)</li>
 * <li>{@link GraphStructure#ARBITRARY_SINGLE_ENTITY_AT_MOST_ONE_DIRECTIONAL_PARENT_TYPE}: {@code dependency}
 * (dependencies between values, which can loop) and {@code concurrent} (values aligned in groups)</li>
 * <li>{@link GraphStructure#LIST_CHAIN}: {@code multi_entity_chain} (previous),
 * {@code multi_entity_chain_next} (next) and {@code mixed_list_chain} (a basic variable on the elements);
 * built as {@link GraphStructure#ARBITRARY} instead: {@code multi_entity_chain_dynamic} (dynamic edges)
 * and {@code latest_departure} (a loop through the chain nodes)</li>
 * </ul>
 */
class GraphStructureDifferentialTest {

    private static final int ENTITY_COUNT = 3;
    private static final int VALUE_COUNT = 9;
    private static final int MOVE_COUNT = 1000;

    @Test
    void singleDirectionalPreviousParent() {
        var entityList = new ArrayList<TestdataDeclarativeSimpleListEntity>();
        for (var i = 0; i < ENTITY_COUNT; i++) {
            entityList.add(new TestdataDeclarativeSimpleListEntity("e" + i, i, 10 * i));
        }
        var valueList = new ArrayList<TestdataDeclarativeSimpleListValue>();
        for (var i = 0; i < VALUE_COUNT; i++) {
            valueList.add(new TestdataDeclarativeSimpleListValue("v" + i, i, 1 + i % 3));
        }
        assignInitially(entityList, valueList, TestdataDeclarativeSimpleListEntity::getValues);
        var solutionDescriptor = TestdataDeclarativeSimpleListSolution.buildSolutionDescriptor();
        assertRandomListMovesMatchArbitraryGraph(solutionDescriptor,
                new TestdataDeclarativeSimpleListSolution(entityList, valueList), GraphStructure.SINGLE_DIRECTIONAL_PARENT,
                solutionDescriptor.getMetaModel().genuineEntity(TestdataDeclarativeSimpleListEntity.class)
                        .listVariable("values", TestdataDeclarativeSimpleListValue.class),
                TestdataDeclarativeSimpleListEntity::getValues, entityList, valueList, MOVE_COUNT);
    }

    @Test
    void singleDirectionalNextParent() {
        var entityList = new ArrayList<TestdataDeclarativeSimpleNextListEntity>();
        for (var i = 0; i < ENTITY_COUNT; i++) {
            entityList.add(new TestdataDeclarativeSimpleNextListEntity("e" + i, i, 100 + 10 * i));
        }
        var valueList = new ArrayList<TestdataDeclarativeSimpleNextListValue>();
        for (var i = 0; i < VALUE_COUNT; i++) {
            valueList.add(new TestdataDeclarativeSimpleNextListValue("v" + i, 1 + i % 3));
        }
        assignInitially(entityList, valueList, TestdataDeclarativeSimpleNextListEntity::getValues);
        var solutionDescriptor = TestdataDeclarativeSimpleNextListSolution.buildSolutionDescriptor();
        assertRandomListMovesMatchArbitraryGraph(solutionDescriptor,
                new TestdataDeclarativeSimpleNextListSolution(entityList, valueList),
                GraphStructure.SINGLE_DIRECTIONAL_PARENT,
                solutionDescriptor.getMetaModel().genuineEntity(TestdataDeclarativeSimpleNextListEntity.class)
                        .listVariable("values", TestdataDeclarativeSimpleNextListValue.class),
                TestdataDeclarativeSimpleNextListEntity::getValues, entityList, valueList, MOVE_COUNT);
    }

    @Test
    void listChainPreviousParent() {
        var entityList = new ArrayList<TestdataMultiEntityChainVehicle>();
        for (var i = 0; i < ENTITY_COUNT; i++) {
            var entity = new TestdataMultiEntityChainVehicle("e" + i, 5 * i);
            if (i > 0) { // Each vehicle starts where the previous one ends.
                entity.setPreviousVehicles(List.of(entityList.get(i - 1)));
            }
            entityList.add(entity);
        }
        var valueList = new ArrayList<TestdataMultiEntityChainVisit>();
        for (var i = 0; i < VALUE_COUNT; i++) {
            valueList.add(new TestdataMultiEntityChainVisit("v" + i, 1 + i % 3, i % 4 != 3));
        }
        assignInitially(entityList, valueList, TestdataMultiEntityChainVehicle::getVisits);
        var solution = new TestdataMultiEntityChainSolution();
        solution.setVehicles(entityList);
        solution.setVisits(valueList);
        var solutionDescriptor = TestdataMultiEntityChainSolution.buildSolutionDescriptor();
        assertRandomListMovesMatchArbitraryGraph(solutionDescriptor, solution, GraphStructure.LIST_CHAIN,
                solutionDescriptor.getMetaModel().genuineEntity(TestdataMultiEntityChainVehicle.class)
                        .listVariable("visits", TestdataMultiEntityChainVisit.class),
                TestdataMultiEntityChainVehicle::getVisits, entityList, valueList, MOVE_COUNT);
        assertBuildsListChainGraph(solutionDescriptor, solution);
    }

    @Test
    void listChainNextParent() {
        var entityList = new ArrayList<TestdataMultiEntityChainNextVehicle>();
        for (var i = 0; i < ENTITY_COUNT; i++) {
            entityList.add(new TestdataMultiEntityChainNextVehicle("e" + i, 100));
        }
        for (var i = 0; i < ENTITY_COUNT - 1; i++) { // Each vehicle ends where the next one starts.
            entityList.get(i).getNextVehicles().add(entityList.get(i + 1));
        }
        var valueList = new ArrayList<TestdataMultiEntityChainNextVisit>();
        for (var i = 0; i < VALUE_COUNT; i++) {
            valueList.add(new TestdataMultiEntityChainNextVisit("v" + i, 1 + i % 3));
        }
        assignInitially(entityList, valueList, TestdataMultiEntityChainNextVehicle::getVisits);
        var solution = new TestdataMultiEntityChainNextSolution();
        solution.setVehicles(entityList);
        solution.setVisits(valueList);
        var solutionDescriptor = TestdataMultiEntityChainNextSolution.buildSolutionDescriptor();
        assertRandomListMovesMatchArbitraryGraph(solutionDescriptor, solution, GraphStructure.LIST_CHAIN,
                solutionDescriptor.getMetaModel().genuineEntity(TestdataMultiEntityChainNextVehicle.class)
                        .listVariable("visits", TestdataMultiEntityChainNextVisit.class),
                TestdataMultiEntityChainNextVehicle::getVisits, entityList, valueList, MOVE_COUNT);
        assertBuildsListChainGraph(solutionDescriptor, solution);
    }

    @Test
    void listChainNextParentWalksBackFromSeveralChangedElements() {
        var vehicle = new TestdataMultiEntityChainNextVehicle("e0", 100);
        var valueList = new ArrayList<TestdataMultiEntityChainNextVisit>();
        for (var i = 0; i < 5; i++) {
            var visit = new TestdataMultiEntityChainNextVisit("v" + i);
            valueList.add(visit);
            vehicle.getVisits().add(visit);
        }
        var solution = new TestdataMultiEntityChainNextSolution();
        solution.setVehicles(List.of(vehicle));
        solution.setVisits(valueList);
        var solutionDescriptor = TestdataMultiEntityChainNextSolution.buildSolutionDescriptor();
        var listVariableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataMultiEntityChainNextVehicle.class)
                .listVariable("visits", TestdataMultiEntityChainNextVisit.class);
        // The visits have the same duration, so after the swap, the walk back from v1 stops at v2, unchanged,
        // and walks again from v3, right before it.
        MoveTester.build(solutionDescriptor.getMetaModel()).using(solution)
                .execute(Moves.swap(listVariableMetaModel, vehicle, 1, vehicle, 3));
        assertMatchesArbitraryGraph(solutionDescriptor, solution, "Swap of v1 and v3");
        assertBuildsListChainGraph(solutionDescriptor, solution);
    }

    @Test
    void listChainWithBasicVariableOnElements() {
        var entityList = new ArrayList<TestdataMixedListChainVehicle>();
        for (var i = 0; i < ENTITY_COUNT; i++) {
            entityList.add(new TestdataMixedListChainVehicle("e" + i));
        }
        var delayList = List.of(0, 1, 2);
        var valueList = new ArrayList<TestdataMixedListChainVisit>();
        for (var i = 0; i < VALUE_COUNT; i++) {
            valueList.add(new TestdataMixedListChainVisit("v" + i, 1 + i % 3, delayList.get(i % delayList.size())));
        }
        assignInitially(entityList, valueList, TestdataMixedListChainVehicle::getVisits);
        var solution = new TestdataMixedListChainSolution(entityList, valueList, delayList);
        var solutionDescriptor = TestdataMixedListChainSolution.buildSolutionDescriptor();
        var metaModel = solutionDescriptor.getMetaModel();
        var delayMetaModel = metaModel.genuineEntity(TestdataMixedListChainVisit.class).basicVariable("delay", Integer.class);
        // A delay changed from one positive value to another leaves its visit unchanged, but not the next one,
        // so the walk goes on past an unchanged element.
        assertRandomListMovesMatchArbitraryGraph(solutionDescriptor, solution, GraphStructure.LIST_CHAIN,
                metaModel.genuineEntity(TestdataMixedListChainVehicle.class)
                        .listVariable("visits", TestdataMixedListChainVisit.class),
                TestdataMixedListChainVehicle::getVisits, entityList, valueList,
                random -> Moves.change(delayMetaModel, valueList.get(random.nextInt(valueList.size())),
                        delayList.get(random.nextInt(delayList.size()))),
                MOVE_COUNT);
        assertBuildsListChainGraph(solutionDescriptor, solution);
    }

    @Test
    void listChainFallsBackOnDynamicEdges() {
        var entityList = new ArrayList<TestdataDynamicMultiEntityChainVehicle>();
        for (var i = 0; i < ENTITY_COUNT; i++) {
            var entity = new TestdataDynamicMultiEntityChainVehicle("e" + i);
            if (i > 0) {
                entity.setPreviousVehicle(entityList.get(i - 1));
            }
            entityList.add(entity);
        }
        var valueList = new ArrayList<TestdataDynamicMultiEntityChainVisit>();
        for (var i = 0; i < VALUE_COUNT; i++) {
            valueList.add(new TestdataDynamicMultiEntityChainVisit("v" + i, 1 + i % 3));
        }
        assignInitially(entityList, valueList, TestdataDynamicMultiEntityChainVehicle::getVisits);
        var solution = new TestdataDynamicMultiEntityChainSolution(entityList, valueList);
        var solutionDescriptor = TestdataDynamicMultiEntityChainSolution.buildSolutionDescriptor();
        var vehicleMetaModel = solutionDescriptor.getMetaModel().genuineEntity(TestdataDynamicMultiEntityChainVehicle.class);
        var previousVehicleMetaModel =
                vehicleMetaModel.basicVariable("previousVehicle", TestdataDynamicMultiEntityChainVehicle.class);
        assertRandomListMovesMatchArbitraryGraph(solutionDescriptor, solution, GraphStructure.LIST_CHAIN,
                vehicleMetaModel.listVariable("visits", TestdataDynamicMultiEntityChainVisit.class),
                TestdataDynamicMultiEntityChainVehicle::getVisits, entityList, valueList,
                random -> {
                    // A vehicle only starts after one before it, if any, since a loop would be structurally flawed.
                    var index = random.nextInt(ENTITY_COUNT);
                    var previousIndex = random.nextInt(index + 1);
                    return Moves.change(previousVehicleMetaModel, entityList.get(index),
                            previousIndex == index ? null : entityList.get(previousIndex));
                },
                MOVE_COUNT);
        assertThat(buildGraph(solutionDescriptor, solution)).isInstanceOf(DefaultVariableReferenceGraph.class);
    }

    @Test
    void listChainFallsBackOnLoopThroughChainNodes() {
        var entityList = new ArrayList<TestdataLatestDepartureVehicle>();
        for (var i = 0; i < ENTITY_COUNT; i++) {
            entityList.add(new TestdataLatestDepartureVehicle("e" + i, 100));
        }
        var valueList = new ArrayList<TestdataLatestDepartureVisit>();
        for (var i = 0; i < VALUE_COUNT; i++) {
            valueList.add(new TestdataLatestDepartureVisit("v" + i, 1 + i % 3));
        }
        assignInitially(entityList, valueList, TestdataLatestDepartureVehicle::getVisits);
        var solution = new TestdataLatestDepartureSolution(entityList, valueList);
        var solutionDescriptor = TestdataLatestDepartureSolution.buildSolutionDescriptor();
        assertRandomListMovesMatchArbitraryGraph(solutionDescriptor, solution, GraphStructure.LIST_CHAIN,
                solutionDescriptor.getMetaModel().genuineEntity(TestdataLatestDepartureVehicle.class)
                        .listVariable("visits", TestdataLatestDepartureVisit.class),
                TestdataLatestDepartureVehicle::getVisits, entityList, valueList, MOVE_COUNT);
        // The arbitrary graph has a node per visit variable, so it never loops on this model.
        assertThat(entityList).allSatisfy(vehicle -> assertThat(vehicle.getDepartureTime())
                .isEqualTo(100 - vehicle.getVisits().stream().mapToInt(TestdataLatestDepartureVisit::getDuration).sum()));
        assertThat(buildGraph(solutionDescriptor, solution)).isInstanceOf(DefaultVariableReferenceGraph.class);
    }

    @Test
    void arbitrarySingleEntity() {
        var entityList = new ArrayList<TestdataDependencyEntity>();
        for (var i = 0; i < ENTITY_COUNT; i++) {
            entityList.add(new TestdataDependencyEntity(LocalDateTime.of(2025, 1, 1, 9 + i, 0)));
        }
        var valueList = new ArrayList<TestdataDependencyValue>();
        for (var i = 0; i < VALUE_COUNT; i++) {
            // Every third value depends on the two values before it; the list order can make them loop.
            var dependencyList = i % 3 == 2 ? List.of(valueList.get(i - 2), valueList.get(i - 1)) : null;
            valueList.add(new TestdataDependencyValue("v" + i, Duration.ofMinutes(10L + i), dependencyList));
        }
        assignInitially(entityList, valueList, TestdataDependencyEntity::getValues);
        var solutionDescriptor = TestdataDependencySolution.buildSolutionDescriptor();
        assertRandomListMovesMatchArbitraryGraph(solutionDescriptor,
                new TestdataDependencySolution(entityList, valueList),
                GraphStructure.ARBITRARY_SINGLE_ENTITY_AT_MOST_ONE_DIRECTIONAL_PARENT_TYPE,
                solutionDescriptor.getMetaModel().genuineEntity(TestdataDependencyEntity.class)
                        .listVariable("values", TestdataDependencyValue.class),
                TestdataDependencyEntity::getValues, entityList, valueList, MOVE_COUNT);
    }

    @Test
    void arbitrarySingleEntityWithAlignedValues() {
        var entityList = new ArrayList<TestdataConcurrentEntity>();
        for (var i = 0; i < ENTITY_COUNT; i++) {
            entityList.add(new TestdataConcurrentEntity("e" + i));
        }
        var valueList = new ArrayList<TestdataConcurrentValue>();
        for (var i = 0; i < VALUE_COUNT; i++) {
            var value = new TestdataConcurrentValue("v" + i);
            valueList.add(value);
            entityList.get(i % ENTITY_COUNT).getValues().add(value);
        }
        // Groups of 2 and 3 values; the other values belong to no group.
        for (var group : List.of(valueList.subList(0, 2), valueList.subList(2, 5))) {
            group.forEach(value -> value.setConcurrentValueGroup(group));
        }
        var solution = new TestdataConcurrentSolution();
        solution.setEntities(entityList);
        solution.setValues(valueList);
        var solutionDescriptor = TestdataConcurrentSolution.buildSolutionDescriptor();
        assertRandomListMovesMatchArbitraryGraph(solutionDescriptor, solution,
                GraphStructure.ARBITRARY_SINGLE_ENTITY_AT_MOST_ONE_DIRECTIONAL_PARENT_TYPE,
                solutionDescriptor.getMetaModel().genuineEntity(TestdataConcurrentEntity.class)
                        .listVariable("values", TestdataConcurrentValue.class),
                TestdataConcurrentEntity::getValues, entityList, valueList, MOVE_COUNT);
    }

    /**
     * Assigns the values to the entities in turn, leaving the last third unassigned.
     */
    private static <Entity_, Value_> void assignInitially(List<Entity_> entityList, List<Value_> valueList,
            Function<Entity_, List<Value_>> listFunction) {
        for (var i = 0; i < 2 * valueList.size() / 3; i++) {
            listFunction.apply(entityList.get(i % entityList.size())).add(valueList.get(i));
        }
    }

    /**
     * The list chain graph falls back to the arbitrary graph when it cannot be built,
     * which would compare the arbitrary graph against itself.
     * Checked after the moves, so that the initial shadow variables are left to the graph under test.
     */
    private static <Solution_> void assertBuildsListChainGraph(SolutionDescriptor<Solution_> solutionDescriptor,
            Solution_ solution) {
        assertThat(buildGraph(solutionDescriptor, solution)).isInstanceOf(ListChainVariableReferenceGraph.class);
    }

    private static <Solution_> VariableReferenceGraph buildGraph(SolutionDescriptor<Solution_> solutionDescriptor,
            Solution_ solution) {
        var scoreDirector = PlannerTestUtils.mockScoreDirector(solutionDescriptor);
        scoreDirector.setWorkingSolution(solution);
        var entities = new ArrayList<>();
        solutionDescriptor.visitAllEntities(solution, entities::add);
        return DefaultShadowVariableSessionFactory.buildGraph(new DefaultShadowVariableSessionFactory.GraphDescriptor<>(
                solutionDescriptor, ChangedVariableNotifier.of(scoreDirector), entities.toArray()));
    }
}
