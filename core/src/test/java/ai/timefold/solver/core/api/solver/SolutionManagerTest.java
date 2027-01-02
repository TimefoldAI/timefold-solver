package ai.timefold.solver.core.api.solver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import ai.timefold.solver.core.api.domain.variable.InconsistentSolutionException;
import ai.timefold.solver.core.api.score.HardSoftScore;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.api.score.analysis.EntityVariablePair;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;
import ai.timefold.solver.core.config.score.director.ScoreDirectorFactoryConfig;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.testdomain.TestdataEntity;
import ai.timefold.solver.core.testdomain.TestdataSolution;
import ai.timefold.solver.core.testdomain.TestdataValue;
import ai.timefold.solver.core.testdomain.list.TestdataListEntity;
import ai.timefold.solver.core.testdomain.list.TestdataListValue;
import ai.timefold.solver.core.testdomain.list.shadowhistory.TestdataListEntityWithShadowHistory;
import ai.timefold.solver.core.testdomain.list.shadowhistory.TestdataListSolutionWithShadowHistory;
import ai.timefold.solver.core.testdomain.list.shadowhistory.TestdataListValueWithShadowHistory;
import ai.timefold.solver.core.testdomain.list.shadowhistory.TestdataListWithShadowHistoryConstraintProvider;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingStoredValuesSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingValue;
import ai.timefold.solver.core.testdomain.list.valuerangeonly.TestdataListValueRangeOnlySolution;
import ai.timefold.solver.core.testdomain.shadow.TestdataShadowedConstraintProviderClass;
import ai.timefold.solver.core.testdomain.shadow.TestdataShadowedEntity;
import ai.timefold.solver.core.testdomain.shadow.TestdataShadowedSolution;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentConstraintProvider;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentEntity;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentSolution;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentValue;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldConstraintProvider;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldEntity;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldSolution;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldValue;
import ai.timefold.solver.core.testutil.PlannerTestUtils;

import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

public class SolutionManagerTest {

    public static final SolverFactory<TestdataShadowedSolution> SOLVER_FACTORY_SHADOWED = SolverFactory.create(
            new SolverConfig()
                    .withSolutionClass(TestdataShadowedSolution.class)
                    .withEntityClasses(TestdataShadowedEntity.class)
                    .withScoreDirectorFactory(
                            new ScoreDirectorFactoryConfig()
                                    .withConstraintProviderClass(TestdataShadowedConstraintProviderClass.class)));
    public static final SolverFactory<TestdataConcurrentSolution> SOLVER_FACTORY_DECLARATIVE_SHADOW = SolverFactory.create(
            new SolverConfig()
                    .withSolutionClass(TestdataConcurrentSolution.class)
                    .withEntityClasses(TestdataConcurrentEntity.class, TestdataConcurrentValue.class)
                    .withConstraintProviderClass(TestdataConcurrentConstraintProvider.class));
    public static final SolverFactory<TestdataListSolutionWithShadowHistory> SOLVER_FACTORY_LIST = SolverFactory.create(
            new SolverConfig()
                    .withSolutionClass(TestdataListSolutionWithShadowHistory.class)
                    .withEntityClasses(TestdataListEntityWithShadowHistory.class, TestdataListValueWithShadowHistory.class)
                    .withScoreDirectorFactory(
                            new ScoreDirectorFactoryConfig()
                                    .withConstraintProviderClass(TestdataListWithShadowHistoryConstraintProvider.class)));

    // ************************************************************************
    // Assertion methods
    // ************************************************************************

    private void assertShadowedListValueAllNull(SoftAssertions softly, TestdataListValueWithShadowHistory current) {
        softly.assertThat(current.getIndex()).isNull();
        softly.assertThat(current.getEntity()).isNull();
        softly.assertThat(current.getPrevious()).isNull();
        softly.assertThat(current.getNext()).isNull();
    }

    private void assertShadowedListValue(SoftAssertions softly, TestdataListValueWithShadowHistory current,
            TestdataListEntityWithShadowHistory entity, int index, TestdataListValueWithShadowHistory previous,
            TestdataListValueWithShadowHistory next) {
        softly.assertThat(current.getIndex()).isEqualTo(index);
        softly.assertThat(current.getEntity()).isEqualTo(entity);
        softly.assertThat(current.getPrevious()).isEqualTo(previous);
        softly.assertThat(current.getNext()).isEqualTo(next);
    }

    // ************************************************************************
    // Update everything
    // ************************************************************************

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateEverything(SolutionManagerSource solutionManagerSource) {
        var solution = TestdataShadowedSolution.generateSolution();

        assertSoftly(softly -> {
            softly.assertThat(solution.getScore()).isNull();
            softly.assertThat(solution.getEntityList().getFirst().getFirstShadow()).isNull();
        });

        var solutionManager = solutionManagerSource.createSolutionManager(SOLVER_FACTORY_SHADOWED);
        assertThat(solutionManager).isNotNull();
        solutionManager.update(solution);

        assertSoftly(softly -> {
            softly.assertThat(solution.getScore()).isNotNull();
            softly.assertThat(solution.getEntityList().getFirst().getFirstShadow()).isNotNull();
        });
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateEverythingList(SolutionManagerSource solutionManagerSource) {
        var a0 = new TestdataListValueWithShadowHistory("a0");
        var a1 = new TestdataListValueWithShadowHistory("a1");
        var a = new TestdataListEntityWithShadowHistory("a", a0, a1);
        var b0 = new TestdataListValueWithShadowHistory("b0");
        var b1 = new TestdataListValueWithShadowHistory("b1");
        var b2 = new TestdataListValueWithShadowHistory("b2");
        var b = new TestdataListEntityWithShadowHistory("b", b0, b1, b2);
        var c0 = new TestdataListValueWithShadowHistory("c0");
        var c = new TestdataListEntityWithShadowHistory("c", c0);
        var d = new TestdataListEntityWithShadowHistory("d");
        var solution = new TestdataListSolutionWithShadowHistory();
        solution.setEntityList(Arrays.asList(a, b, c, d));
        solution.setValueList(Arrays.asList(a0, a1, b0, b1, b2, c0));

        assertSoftly(softly -> {
            softly.assertThat(solution.getScore()).isNull();
            assertShadowedListValueAllNull(softly, a0);
            assertShadowedListValueAllNull(softly, a1);
            assertShadowedListValueAllNull(softly, b0);
            assertShadowedListValueAllNull(softly, b1);
            assertShadowedListValueAllNull(softly, b2);
            assertShadowedListValueAllNull(softly, c0);
        });

        var solutionManager = solutionManagerSource.createSolutionManager(SOLVER_FACTORY_LIST);
        assertThat(solutionManager).isNotNull();
        solutionManager.update(solution);

        assertSoftly(softly -> {
            softly.assertThat(solution.getScore()).isNotNull();
            assertShadowedListValue(softly, a0, a, 0, null, a1);
            assertShadowedListValue(softly, a1, a, 1, a0, null);
            assertShadowedListValue(softly, b0, b, 0, null, b1);
            assertShadowedListValue(softly, b1, b, 1, b0, b2);
            assertShadowedListValue(softly, b2, b, 2, b1, null);
            assertShadowedListValue(softly, c0, c, 0, null, null);
        });
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void computeProblemSizeStatisticsDoesNotUpdate(SolutionManagerSource solutionManagerSource) {
        var solverFactory =
                SolverFactory.<TestdataSolution> create(
                        PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class));
        var solution = PlannerTestUtils.generateTestdataSolution("s1", 2);
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);

        var statistics = solutionManager.computeProblemSizeStatistics(solution);

        assertSoftly(softly -> {
            softly.assertThat(statistics.entityCount()).isEqualTo(2L);
            softly.assertThat(statistics.variableCount()).isEqualTo(2L);
            softly.assertThat(statistics.approximateValueCount()).isEqualTo(2L);
            softly.assertThat(statistics.approximateProblemSizeLog()).isCloseTo(Math.log10(4), within(0.01));
            softly.assertThat(solution.getScore()).isNull();
        });
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void computeProblemSizeStatisticsUpdateAll(SolutionManagerSource solutionManagerSource) {
        var solverFactory =
                SolverFactory.<TestdataSolution> create(
                        PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class));
        var solution = PlannerTestUtils.generateTestdataSolution("s1", 2);
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);
        var expected = solutionManager.computeProblemSizeStatistics(solution);

        var statistics = solutionManager.computeProblemSizeStatistics(solution, SolutionUpdatePolicy.UPDATE_ALL);

        assertSoftly(softly -> {
            softly.assertThat(statistics).isEqualTo(expected);
            softly.assertThat(solution.getScore()).isNotNull();
        });
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void computeProblemSizeStatisticsWithStaleListShadows(SolutionManagerSource solutionManagerSource) {
        var a0 = new TestdataListValueWithShadowHistory("a0");
        var a1 = new TestdataListValueWithShadowHistory("a1");
        var a = new TestdataListEntityWithShadowHistory("a", a0, a1);
        var b0 = new TestdataListValueWithShadowHistory("b0");
        var b = new TestdataListEntityWithShadowHistory("b", b0);
        var c = new TestdataListEntityWithShadowHistory("c");
        var solution = new TestdataListSolutionWithShadowHistory();
        solution.setEntityList(Arrays.asList(a, b, c));
        solution.setValueList(Arrays.asList(a0, a1, b0));
        var solutionManager = solutionManagerSource.createSolutionManager(SOLVER_FACTORY_LIST);

        var statistics = solutionManager.computeProblemSizeStatistics(solution);

        assertSoftly(softly -> {
            softly.assertThat(statistics.entityCount()).isEqualTo(3L);
            softly.assertThat(statistics.approximateValueCount()).isEqualTo(3L);
            softly.assertThat(solution.getScore()).isNull();
            assertShadowedListValueAllNull(softly, a0);
        });

        var updatedStatistics =
                solutionManager.computeProblemSizeStatistics(solution, SolutionUpdatePolicy.UPDATE_SHADOW_VARIABLES_ONLY);

        assertSoftly(softly -> {
            softly.assertThat(updatedStatistics).isEqualTo(statistics);
            softly.assertThat(solution.getScore()).isNull();
            assertShadowedListValue(softly, a0, a, 0, null, a1);
            assertShadowedListValue(softly, b0, b, 0, null, null);
        });
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateInconsistent(SolutionManagerSource solutionManagerSource) {
        var entity1 = new TestdataDependencyNoInconsistentFieldEntity("e1");
        var valueA1 = new TestdataDependencyNoInconsistentFieldValue("a1");
        var valueA2 = new TestdataDependencyNoInconsistentFieldValue("a2", Duration.ofHours(1L), List.of(valueA1));
        entity1.setValues(List.of(valueA2, valueA1));
        var inconsistentSolution =
                new TestdataDependencyNoInconsistentFieldSolution(List.of(entity1), List.of(valueA1, valueA2));

        var solverFactory = SolverFactory.create(new SolverConfig()
                .withSolutionClass(TestdataDependencyNoInconsistentFieldSolution.class)
                .withEntityClasses(TestdataDependencyNoInconsistentFieldEntity.class,
                        TestdataDependencyNoInconsistentFieldValue.class)
                .withConstraintProviderClass(TestdataDependencyNoInconsistentFieldConstraintProvider.class));
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);
        assertThat(solutionManager).isNotNull();

        assertThatCode(() -> solutionManager.update(inconsistentSolution))
                .isInstanceOf(InconsistentSolutionException.class)
                .hasMessageContainingAll("The solution (",
                        "is inconsistent", "Solution update", "requires a consistent solution")
                .hasFieldOrPropertyWithValue("solution", inconsistentSolution)
                .matches(exception -> {
                    var inconsistentGroups = ((InconsistentSolutionException) exception).getVariableLoops();
                    if (inconsistentGroups.size() != 1) {
                        return false;
                    }
                    return inconsistentGroups.getFirst().involvedVariableSet()
                            .equals(Set.of(
                                    new EntityVariablePair(valueA1, "startTime"),
                                    new EntityVariablePair(valueA1, "endTime"),
                                    new EntityVariablePair(valueA2, "startTime"),
                                    new EntityVariablePair(valueA2, "endTime")));
                });
    }

    // ************************************************************************
    // Update shadow variables only
    // ************************************************************************

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateOnlyShadowVariables(SolutionManagerSource solutionManagerSource) {
        var solution = TestdataShadowedSolution.generateSolution();

        assertSoftly(softly -> {
            softly.assertThat(solution.getScore()).isNull();
            softly.assertThat(solution.getEntityList().getFirst().getFirstShadow()).isNull();
        });

        var solutionManager = solutionManagerSource.createSolutionManager(SOLVER_FACTORY_SHADOWED);
        assertThat(solutionManager).isNotNull();
        solutionManager.update(solution, SolutionUpdatePolicy.UPDATE_SHADOW_VARIABLES_ONLY);

        assertSoftly(softly -> {
            softly.assertThat(solution.getScore()).isNull();
            softly.assertThat(solution.getEntityList().getFirst().getFirstShadow()).isNotNull();
        });
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateOnlyShadowVariablesClearsStaleShadowsOfUnassignedListValue(SolutionManagerSource solutionManagerSource) {
        var a0 = new TestdataListValueWithShadowHistory("a0");
        var a = new TestdataListEntityWithShadowHistory("a", a0);
        var b = new TestdataListEntityWithShadowHistory("b");
        var unassigned = new TestdataListValueWithShadowHistory("unassigned");
        // Stale shadows, as if the value was removed from b's list without updating them.
        unassigned.setEntity(b);
        unassigned.setIndex(0);
        unassigned.setPrevious(a0);
        unassigned.setNext(a0);
        var solution = new TestdataListSolutionWithShadowHistory();
        solution.setEntityList(Arrays.asList(a, b));
        solution.setValueList(Arrays.asList(a0, unassigned));

        var solutionManager = solutionManagerSource.createSolutionManager(SOLVER_FACTORY_LIST);
        solutionManager.update(solution, SolutionUpdatePolicy.UPDATE_SHADOW_VARIABLES_ONLY);

        assertSoftly(softly -> {
            assertShadowedListValue(softly, a0, a, 0, null, null);
            assertShadowedListValueAllNull(softly, unassigned);
        });
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateClearsStaleShadowsOfListValueInNoValueRange(SolutionManagerSource solutionManagerSource) {
        var solverFactory = SolverFactory.<TestdataListEntityProvidingStoredValuesSolution> create(new SolverConfig()
                .withSolutionClass(TestdataListEntityProvidingStoredValuesSolution.class)
                .withEntityClasses(TestdataListEntityProvidingEntity.class, TestdataListEntityProvidingValue.class)
                .withConstraintProviderClass(TestdataListEntityProvidingPenalizingConstraintProvider.class));
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);

        for (var solutionUpdatePolicy : List.of(SolutionUpdatePolicy.UPDATE_SHADOW_VARIABLES_ONLY,
                SolutionUpdatePolicy.UPDATE_ALL)) {
            var x = new TestdataListEntityProvidingValue("x");
            var m = new TestdataListEntityProvidingValue("m");
            var e1 = new TestdataListEntityProvidingEntity("e1", new ArrayList<>(List.of(x, m)),
                    new ArrayList<>(List.of(x, m)));
            var solution = new TestdataListEntityProvidingStoredValuesSolution();
            solution.setEntityList(List.of(e1));
            solution.setValueList(List.of(x, m));
            solutionManager.update(solution, solutionUpdatePolicy);

            // x leaves the list and every value range, but stays in the entity collection.
            e1.getValueList().remove(x);
            e1.getValueRange().remove(x);
            solutionManager.update(solution, solutionUpdatePolicy);

            assertSoftly(softly -> {
                softly.assertThat(x.getEntity()).as(solutionUpdatePolicy.name()).isNull();
                softly.assertThat(x.getIndex()).as(solutionUpdatePolicy.name()).isNull();
                softly.assertThat(m.getEntity()).as(solutionUpdatePolicy.name()).isEqualTo(e1);
                softly.assertThat(m.getIndex()).as(solutionUpdatePolicy.name()).isZero();
            });
        }
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateFailsOnUnassignedListValueOnlyInTheValueRange(SolutionManagerSource solutionManagerSource) {
        var solverFactory = SolverFactory.<TestdataListEntityProvidingStoredValuesSolution> create(new SolverConfig()
                .withSolutionClass(TestdataListEntityProvidingStoredValuesSolution.class)
                .withEntityClasses(TestdataListEntityProvidingEntity.class, TestdataListEntityProvidingValue.class)
                .withConstraintProviderClass(TestdataListEntityProvidingPenalizingConstraintProvider.class));
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);

        var x = new TestdataListEntityProvidingValue("x");
        var solution = new TestdataListEntityProvidingStoredValuesSolution();
        solution.setEntityList(List.of(new TestdataListEntityProvidingEntity("e1", new ArrayList<>(List.of(x)))));
        solution.setValueList(List.of()); // The value range of e1 holds x, but no entity collection does.

        assertThatThrownBy(() -> solutionManager.update(solution))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("The value (x) in the value range of the planning variable (valueList)")
                .hasMessageContaining("is a planning entity, but it is not in the solution's entity collections");
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateFailsOnListValueOnlyInTheValueRange(SolutionManagerSource solutionManagerSource) {
        // No entity collection holds the values, so nothing would update their shadow variables.
        var solverFactory = SolverFactory.<TestdataListValueRangeOnlySolution> create(new SolverConfig()
                .withSolutionClass(TestdataListValueRangeOnlySolution.class)
                .withEntityClasses(TestdataListEntity.class, TestdataListValue.class)
                .withConstraintProviderClass(TestdataListEntityPenalizingConstraintProvider.class));
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);

        for (var solutionUpdatePolicy : List.of(SolutionUpdatePolicy.UPDATE_SHADOW_VARIABLES_ONLY,
                SolutionUpdatePolicy.UPDATE_ALL)) {
            var v1 = new TestdataListValue("v1");
            var v2 = new TestdataListValue("v2");
            var solution = new TestdataListValueRangeOnlySolution();
            solution.setEntityList(List.of(new TestdataListEntity("e1", v1), new TestdataListEntity("e2")));
            solution.setValueList(List.of(v1, v2));

            assertThatThrownBy(() -> solutionManager.update(solution, solutionUpdatePolicy))
                    .as(solutionUpdatePolicy.name())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The value (v1) of the planning variable (valueList) of the entity (e1)")
                    .hasMessageContaining("is a planning entity, but it is not in the solution's entity collections");
        }
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateOnlyShadowVariablesInconsistent(SolutionManagerSource solutionManagerSource) {
        var entity1 = new TestdataDependencyNoInconsistentFieldEntity("e1");
        var valueA1 = new TestdataDependencyNoInconsistentFieldValue("a1");
        var valueA2 = new TestdataDependencyNoInconsistentFieldValue("a2", Duration.ofHours(1L), List.of(valueA1));
        entity1.setValues(List.of(valueA2, valueA1));
        var inconsistentSolution =
                new TestdataDependencyNoInconsistentFieldSolution(List.of(entity1), List.of(valueA1, valueA2));

        var solverFactory = SolverFactory.create(new SolverConfig()
                .withSolutionClass(TestdataDependencyNoInconsistentFieldSolution.class)
                .withEntityClasses(TestdataDependencyNoInconsistentFieldEntity.class,
                        TestdataDependencyNoInconsistentFieldValue.class)
                .withConstraintProviderClass(TestdataDependencyNoInconsistentFieldConstraintProvider.class));
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);
        assertThat(solutionManager).isNotNull();

        assertThatCode(() -> solutionManager.update(inconsistentSolution))
                .isInstanceOf(InconsistentSolutionException.class)
                .hasMessageContainingAll("The solution (",
                        "is inconsistent", "Solution update", "requires a consistent solution")
                .hasFieldOrPropertyWithValue("solution", inconsistentSolution)
                .matches(exception -> {
                    var inconsistentGroups = ((InconsistentSolutionException) exception).getVariableLoops();
                    if (inconsistentGroups.size() != 1) {
                        return false;
                    }
                    return inconsistentGroups.getFirst().involvedVariableSet()
                            .equals(Set.of(
                                    new EntityVariablePair(valueA1, "startTime"),
                                    new EntityVariablePair(valueA1, "endTime"),
                                    new EntityVariablePair(valueA2, "startTime"),
                                    new EntityVariablePair(valueA2, "endTime")));
                });
    }

    @Test
    void updateShadowVariableFailsIfReferencedEntitiesAreNotGiven() {
        var e1 = new TestdataConcurrentEntity("e1");
        var e2 = new TestdataConcurrentEntity("e2");

        var a1 = new TestdataConcurrentValue("a1");
        var a2 = new TestdataConcurrentValue("a2");
        var b1 = new TestdataConcurrentValue("b1");
        var b2 = new TestdataConcurrentValue("b2");

        var groupA = List.of(a1, a2);
        var groupB = List.of(b1, b2);

        a1.setConcurrentValueGroup(groupA);
        a2.setConcurrentValueGroup(groupA);

        b1.setConcurrentValueGroup(groupB);
        b2.setConcurrentValueGroup(groupB);

        e1.setValues(List.of(a1, b1));
        e2.setValues(List.of(b2, a2));

        b1.setPreviousValue(a1);
        a2.setPreviousValue(b2);

        a1.setNextValue(b1);
        b2.setNextValue(a2);

        a1.setEntity(e1);
        b1.setEntity(e1);
        a2.setEntity(e2);
        b2.setEntity(e2);

        assertThatCode(() -> SolutionManager.updateShadowVariables(TestdataConcurrentSolution.class, a1, e1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContainingAll(
                        "The entity's (%s) shadow variable (serviceStartTime) refers to a declarative shadow variable on a non-given entity (%s)"
                                .formatted(a1,
                                        a2),
                        "The entity's (%s) shadow variable (serviceReadyTime) refers to a declarative shadow variable on a non-given entity (%s)"
                                .formatted(a2,
                                        b2),
                        "The entity's (%s) shadow variable (serviceStartTime) refers to a declarative shadow variable on a non-given entity (%s)"
                                .formatted(b2, b1));
    }

    // ************************************************************************
    // Update score only
    // ************************************************************************

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateOnlyScore(SolutionManagerSource solutionManagerSource) {
        var solution = TestdataShadowedSolution.generateSolution();

        assertSoftly(softly -> {
            softly.assertThat(solution.getScore()).isNull();
            softly.assertThat(solution.getEntityList().getFirst().getFirstShadow()).isNull();
        });

        var solutionManager = solutionManagerSource.createSolutionManager(SOLVER_FACTORY_SHADOWED);
        assertThat(solutionManager).isNotNull();
        solutionManager.update(solution, SolutionUpdatePolicy.UPDATE_SCORE_ONLY);

        assertSoftly(softly -> {
            softly.assertThat(solution.getScore()).isNotNull();
            softly.assertThat(solution.getEntityList().getFirst().getFirstShadow()).isNull();
        });
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateOnlyScoreDeclarativeShadows(SolutionManagerSource solutionManagerSource) {
        var solution = new TestdataConcurrentSolution();
        var e1 = new TestdataConcurrentEntity("e1");
        var e2 = new TestdataConcurrentEntity("e2");

        var a1 = new TestdataConcurrentValue("a1");
        var a2 = new TestdataConcurrentValue("a2");
        var b1 = new TestdataConcurrentValue("b1");
        var b2 = new TestdataConcurrentValue("b2");

        var groupA = List.of(a1, a2);
        var groupB = List.of(b1, b2);

        var entities = List.of(e1, e2);
        var values = List.of(a1, a2, b1, b2);

        a1.setConcurrentValueGroup(groupA);
        a2.setConcurrentValueGroup(groupA);

        b1.setConcurrentValueGroup(groupB);
        b2.setConcurrentValueGroup(groupB);

        e1.setValues(List.of(a1, b1));
        e2.setValues(List.of(b2, a2));

        b1.setPreviousValue(a1);
        a2.setPreviousValue(b2);

        a1.setNextValue(b1);
        b2.setNextValue(a2);

        a1.setIndex(0);
        a2.setIndex(1);

        b1.setIndex(1);
        b2.setIndex(0);

        a1.setEntity(e1);
        b1.setEntity(e1);
        a2.setEntity(e2);
        b2.setEntity(e2);

        a1.setInconsistent(true);
        a2.setInconsistent(true);
        b1.setInconsistent(true);
        b2.setInconsistent(true);

        solution.setEntities(entities);
        solution.setValues(values);

        var solutionManager = solutionManagerSource.createSolutionManager(SOLVER_FACTORY_DECLARATIVE_SHADOW);
        var score = solutionManager.update(solution, SolutionUpdatePolicy.UPDATE_SCORE_ONLY);
        assertThat(score).isEqualTo(HardSoftScore.ofHard(-4));
        assertThat(solution.getScore()).isEqualTo(HardSoftScore.ofHard(-4));
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateOnlyScoreFailsIfListVariableInconsistent(SolutionManagerSource solutionManagerSource) {
        var solution = new TestdataConcurrentSolution();
        var e1 = new TestdataConcurrentEntity("e1");
        var e2 = new TestdataConcurrentEntity("e2");

        var a1 = new TestdataConcurrentValue("a1");
        var a2 = new TestdataConcurrentValue("a2");
        var b1 = new TestdataConcurrentValue("b1");
        var b2 = new TestdataConcurrentValue("b2");

        var groupA = List.of(a1, a2);
        var groupB = List.of(b1, b2);

        var entities = List.of(e1, e2);
        var values = List.of(a1, a2, b1, b2);

        a1.setConcurrentValueGroup(groupA);
        a2.setConcurrentValueGroup(groupA);

        b1.setConcurrentValueGroup(groupB);
        b2.setConcurrentValueGroup(groupB);

        e1.setValues(List.of(a1, b1));
        e2.setValues(List.of(b2, a2));

        b1.setPreviousValue(a1);
        a2.setPreviousValue(b2);

        a1.setNextValue(b1);
        b2.setNextValue(a2);

        a1.setIndex(0);
        a2.setIndex(1);

        b1.setIndex(1);
        b2.setIndex(0);

        a1.setEntity(e1);
        b1.setEntity(e2);
        a2.setEntity(e2);
        b2.setEntity(e2);

        a1.setInconsistent(true);
        a2.setInconsistent(true);
        b1.setInconsistent(true);
        b2.setInconsistent(true);

        solution.setEntities(entities);
        solution.setValues(values);

        var solutionManager = solutionManagerSource.createSolutionManager(SOLVER_FACTORY_DECLARATIVE_SHADOW);
        assertThat(solutionManager).isNotNull();
        assertThatCode(() -> solutionManager.update(solution, SolutionUpdatePolicy.UPDATE_SCORE_ONLY)).hasMessageContainingAll(
                "The entity (e1)" +
                        " has a list variable (values)" +
                        " and one of its elements (e1 -> a1 -> b1)" +
                        " which has a shadow variable (entity)" +
                        " has an oldInverseEntity (e2) which is not that entity.");
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateVisitsProblemFacts(SolutionManagerSource solutionManagerSource) {
        var solverFactory = SolverFactory.<TestdataSolution> create(new SolverConfig()
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withConstraintProviderClass(TestdataValuePenalizingConstraintProvider.class));
        var solution = TestdataSolution.generateSolution(3, 2);
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);

        // Without lookup, the problem facts must still reach the score director.
        var score = solutionManager.update(solution, SolutionUpdatePolicy.UPDATE_SCORE_ONLY);
        assertThat(score).isEqualTo(SimpleScore.of(-3));
    }

    // ************************************************************************
    // Value range validation
    // ************************************************************************

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateScoreFailsOnValueOutsideOfValueRange(SolutionManagerSource solutionManagerSource) {
        var solverFactory = SolverFactory.<TestdataSolution> create(new SolverConfig()
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withConstraintProviderClass(TestdataValuePenalizingConstraintProvider.class));
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);

        // The score relies on the value ranges being validated.
        for (var solutionUpdatePolicy : List.of(SolutionUpdatePolicy.UPDATE_SCORE_ONLY, SolutionUpdatePolicy.UPDATE_ALL)) {
            var solution = TestdataSolution.generateSolution(3, 2);
            solution.getEntityList().get(0).setValue(new TestdataValue("x"));
            assertThatThrownBy(() -> solutionManager.update(solution, solutionUpdatePolicy))
                    .as(solutionUpdatePolicy.name())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The value (x)")
                    .hasMessageContaining("outside of the related value range");
        }
    }

    @ParameterizedTest
    @EnumSource(SolutionManagerSource.class)
    void updateShadowVariablesOnlyDoesNotValidateValueRanges(SolutionManagerSource solutionManagerSource) {
        var solverFactory = SolverFactory.<TestdataSolution> create(new SolverConfig()
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withConstraintProviderClass(TestdataValuePenalizingConstraintProvider.class));
        var solution = TestdataSolution.generateSolution(3, 2);
        solution.getEntityList().get(0).setValue(new TestdataValue("x"));
        var solutionManager = solutionManagerSource.createSolutionManager(solverFactory);

        // Nothing reads the score or the unassigned count during a shadow variable update.
        assertThatCode(() -> solutionManager.update(solution, SolutionUpdatePolicy.UPDATE_SHADOW_VARIABLES_ONLY))
                .doesNotThrowAnyException();
    }

    // ************************************************************************
    // Nested classes
    // ************************************************************************

    public static final class TestdataValuePenalizingConstraintProvider implements ConstraintProvider {

        @Override
        public Constraint[] defineConstraints(ConstraintFactory constraintFactory) {
            return new Constraint[] {
                    constraintFactory.forEach(TestdataValue.class)
                            .penalize(SimpleScore.ONE)
                            .asConstraint("Penalize every value")
            };
        }

    }

    public static final class TestdataListEntityPenalizingConstraintProvider implements ConstraintProvider {

        @Override
        public Constraint[] defineConstraints(ConstraintFactory constraintFactory) {
            return new Constraint[] {
                    constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE)
                            .asConstraint("Penalize every entity")
            };
        }

    }

    public static final class TestdataListEntityProvidingPenalizingConstraintProvider implements ConstraintProvider {

        @Override
        public Constraint[] defineConstraints(ConstraintFactory constraintFactory) {
            return new Constraint[] {
                    constraintFactory.forEach(TestdataListEntityProvidingEntity.class)
                            .penalize(SimpleScore.ONE)
                            .asConstraint("Penalize every entity")
            };
        }

    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public enum SolutionManagerSource {

        FROM_SOLVER_FACTORY(SolutionManager::create),
        FROM_SOLVER_MANAGER(solverFactory -> SolutionManager.create(SolverManager.create(solverFactory)));

        private final Function<SolverFactory, SolutionManager> solutionManagerConstructor;

        SolutionManagerSource(Function<SolverFactory, SolutionManager> SolutionManagerConstructor) {
            this.solutionManagerConstructor = SolutionManagerConstructor;
        }

        public <Solution_, Score_ extends Score<Score_>> SolutionManager<Solution_, Score_>
                createSolutionManager(SolverFactory<Solution_> solverFactory) {
            return solutionManagerConstructor.apply(solverFactory);
        }

    }

}
