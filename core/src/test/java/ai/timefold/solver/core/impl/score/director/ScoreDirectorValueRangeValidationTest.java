package ai.timefold.solver.core.impl.score.director;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.config.solver.EnvironmentMode;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.score.director.easy.EasyScoreDirectorFactory;
import ai.timefold.solver.core.impl.solver.thread.ChildThreadType;
import ai.timefold.solver.core.testdomain.TestdataSolution;
import ai.timefold.solver.core.testdomain.TestdataValue;
import ai.timefold.solver.core.testdomain.common.TestdataSortableValue;
import ai.timefold.solver.core.testdomain.list.TestdataListEntity;
import ai.timefold.solver.core.testdomain.list.TestdataListSolution;
import ai.timefold.solver.core.testdomain.list.TestdataListValue;
import ai.timefold.solver.core.testdomain.list.sort.comparator.TestdataListSortableEntity;
import ai.timefold.solver.core.testdomain.list.sort.comparator.TestdataListSortableSolution;
import ai.timefold.solver.core.testdomain.mixed.singleentity.TestdataMixedSolution;
import ai.timefold.solver.core.testdomain.pinned.TestdataPinnedEntity;
import ai.timefold.solver.core.testdomain.pinned.TestdataPinnedSolution;
import ai.timefold.solver.core.testdomain.shadow.basic.TestdataBasicVarEntity;
import ai.timefold.solver.core.testdomain.shadow.basic.TestdataBasicVarSolution;
import ai.timefold.solver.core.testdomain.shadow.basic.TestdataBasicVarValue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ScoreDirectorValueRangeValidationTest {

    private static final String OUTSIDE_OF_VALUE_RANGE_MESSAGE = "outside of the related value range";
    private static final String ENTITY_IN_PROBLEM_FACTS_MESSAGE =
            "has a problem fact member (problemFacts) that holds a planning entity";
    private static final String ENTITY_NOT_IN_SOLUTION_MESSAGE =
            "is a planning entity, but it is not in the solution's entity collections";

    // ************************************************************************
    // Helper methods
    // ************************************************************************

    private static <Solution_> AbstractScoreDirector<Solution_, SimpleScore, ?> buildScoreDirector(
            SolutionDescriptor<Solution_> solutionDescriptor, boolean lookUpEnabled, boolean valueRangeValidationEnabled) {
        return buildScoreDirector(solutionDescriptor, EnvironmentMode.NO_ASSERT, lookUpEnabled, valueRangeValidationEnabled);
    }

    private static <Solution_> AbstractScoreDirector<Solution_, SimpleScore, ?> buildScoreDirector(
            SolutionDescriptor<Solution_> solutionDescriptor, EnvironmentMode environmentMode, boolean lookUpEnabled,
            boolean valueRangeValidationEnabled) {
        var scoreDirectorFactory =
                new EasyScoreDirectorFactory<>(solutionDescriptor, solution -> SimpleScore.ZERO, environmentMode);
        return scoreDirectorFactory.createScoreDirectorBuilder()
                .withLookUpEnabled(lookUpEnabled)
                .withAssertValueRange(valueRangeValidationEnabled)
                .build();
    }

    /**
     * The value range is [v1, v2, v3], but the list of the entity a is [v1, x].
     * The values v2 and v3 are unassigned, yet counting the values gives 3 - 2 = 1.
     */
    private static TestdataListSolution generateListSolutionWithValueOutsideOfValueRange() {
        var v1 = new TestdataListValue("v1");
        var v2 = new TestdataListValue("v2");
        var v3 = new TestdataListValue("v3");
        var x = new TestdataListValue("x");
        var solution = new TestdataListSolution();
        solution.setValueList(new ArrayList<>(List.of(v1, v2, v3)));
        solution.setEntityList(new ArrayList<>(List.of(new TestdataListEntity("a", v1, x), new TestdataListEntity("b"))));
        return solution;
    }

    /**
     * The values are problem facts, not entities: their list has no shadow variables.
     * The descriptor is built by hand because {@link TestdataListSortableSolution#buildSolutionDescriptor()}
     * registers the value class as an entity.
     */
    private static SolutionDescriptor<TestdataListSortableSolution> buildListSortableSolutionDescriptor() {
        return SolutionDescriptor.buildSolutionDescriptor(TestdataListSortableSolution.class,
                TestdataListSortableEntity.class);
    }

    /**
     * The value list holds the values v1 to vN (the value range), and the entity a holds the first assignedCount of them.
     */
    private static TestdataListSortableSolution generateListSortableSolution(int valueCount, int assignedCount) {
        var valueList = new ArrayList<TestdataSortableValue>();
        for (var i = 1; i <= valueCount; i++) {
            valueList.add(new TestdataSortableValue("v" + i, i));
        }
        var entity = new TestdataListSortableEntity("a", 0);
        entity.setValueList(new ArrayList<>(valueList.subList(0, assignedCount)));
        var solution = new TestdataListSortableSolution();
        solution.setValueList(valueList);
        solution.setEntityList(new ArrayList<>(List.of(entity)));
        return solution;
    }

    /**
     * The init score and the initialization statistics must agree with the unassigned count of the list variable state.
     */
    private static void assertInitScore(AbstractScoreDirector<?, SimpleScore, ?> scoreDirector, int expectedInitScore) {
        assertThat(scoreDirector.getWorkingInitScore()).isEqualTo(expectedInitScore);
        assertThat(scoreDirector.getValueRangeManager().getInitializationStatistics().unassignedValueCount())
                .isEqualTo(-expectedInitScore);
    }

    private static TestdataSolution generateBasicSolutionWithValueOutsideOfValueRange() {
        var solution = TestdataSolution.generateSolution(2, 2);
        solution.getEntityList().get(0).setValue(new TestdataValue("x"));
        return solution;
    }

    // ************************************************************************
    // Validation of the working solution
    // ************************************************************************

    @Test
    void setWorkingSolutionFailsOnListValueOutsideOfValueRange() {
        var solution = generateListSolutionWithValueOutsideOfValueRange();
        try (var scoreDirector = buildScoreDirector(TestdataListSolution.buildSolutionDescriptor(), false, true)) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The value (x)")
                    .hasMessageContaining(OUTSIDE_OF_VALUE_RANGE_MESSAGE);
        }
    }

    @Test
    void setWorkingSolutionFailsOnBasicValueOutsideOfValueRange() {
        var solution = generateBasicSolutionWithValueOutsideOfValueRange();
        try (var scoreDirector = buildScoreDirector(TestdataSolution.buildSolutionDescriptor(), false, true)) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The value (x)")
                    .hasMessageContaining(OUTSIDE_OF_VALUE_RANGE_MESSAGE);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void setWorkingSolutionFailsOnPinnedEntityWithNullValue(boolean valueRangeValidationEnabled) {
        // The variable does not allow unassigned values, so a pinned entity must not hold null.
        var solution = new TestdataPinnedSolution("s1");
        solution.setValueList(new ArrayList<>(List.of(new TestdataValue("v1"))));
        solution.setEntityList(new ArrayList<>(List.of(new TestdataPinnedEntity("e1", null, true))));
        try (var scoreDirector =
                buildScoreDirector(TestdataPinnedSolution.buildSolutionDescriptor(), false, valueRangeValidationEnabled)) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The entity (e1) has a variable (value) pinned to null");
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void setWorkingSolutionFailsOnPinnedEntityWithNullValueInMixedModel(boolean valueRangeValidationEnabled) {
        // Same as above, but the entity also has a list variable: the basic variable still does not allow unassigned values.
        var solution = TestdataMixedSolution.generateUninitializedSolution(1, 1, 1);
        var entity = solution.getEntityList().get(0);
        entity.setPinned(true);
        entity.setBasicValue(null);
        entity.setSecondBasicValue(solution.getOtherValueList().get(0));
        try (var scoreDirector =
                buildScoreDirector(TestdataMixedSolution.buildSolutionDescriptor(), false, valueRangeValidationEnabled)) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("has a variable (basicValue) pinned to null");
        }
    }

    @Test
    void setWorkingSolutionAcceptsPinnedEntityWithAssignedValuesInMixedModel() {
        var solution = TestdataMixedSolution.generateUninitializedSolution(1, 1, 1);
        var entity = solution.getEntityList().get(0);
        entity.setPinned(true);
        entity.setBasicValue(solution.getOtherValueList().get(0));
        entity.setSecondBasicValue(solution.getOtherValueList().get(0));
        try (var scoreDirector = buildScoreDirector(TestdataMixedSolution.buildSolutionDescriptor(), false, true)) {
            assertThatCode(() -> scoreDirector.setWorkingSolution(solution)).doesNotThrowAnyException();
        }
    }

    @Test
    void setWorkingSolutionDoesNotValidateWhenDisabled() {
        // The value x is an entity that is in no entity collection, which fails even without value range validation.
        var solution = generateListSolutionWithValueOutsideOfValueRange();
        try (var scoreDirector = buildScoreDirector(TestdataListSolution.buildSolutionDescriptor(), false, false)) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(ENTITY_NOT_IN_SOLUTION_MESSAGE);
        }
    }

    @Test
    void setWorkingSolutionDoesNotValidateFactValuesWhenDisabled() {
        var solution = generateListSortableSolution(List.of("v1", "v2", "v3"), "v1", "x");
        try (var scoreDirector = buildScoreDirector(buildListSortableSolutionDescriptor(), false, false)) {
            scoreDirector.setWorkingSolution(solution);
            var listVariableState =
                    scoreDirector.getListVariableState(scoreDirector.getSolutionDescriptor().getListVariableDescriptor());
            // The counts are wrong without any error: v2 and v3 are unassigned.
            assertThat(scoreDirector.getWorkingInitScore()).isEqualTo(-1);
            assertThat(listVariableState.getUnassignedCount()).isEqualTo(1);
        }
    }

    @Test
    void setWorkingSolutionFailsOnBasicEntityValueNotInSolution() {
        var entity = new TestdataBasicVarEntity("e1", new TestdataBasicVarValue("outside", Duration.ofDays(1)));
        var solution = new TestdataBasicVarSolution(new ArrayList<>(List.of(entity)), new ArrayList<>(), new ArrayList<>());
        try (var scoreDirector = buildScoreDirector(TestdataBasicVarSolution.buildSolutionDescriptor(), false, false)) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The value (outside")
                    .hasMessageContaining(ENTITY_NOT_IN_SOLUTION_MESSAGE);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void setWorkingSolutionNamesValueOutsideOfValueRangeWhenListsExceedIt(boolean valueRangeValidationEnabled) {
        // The value range is [v1, v2], but the list is [v1, v2, x]: counting gives 2 - 3 = -1.
        var v1 = new TestdataListValue("v1");
        var v2 = new TestdataListValue("v2");
        var solution = new TestdataListSolution();
        solution.setValueList(new ArrayList<>(List.of(v1, v2)));
        solution.setEntityList(new ArrayList<>(List.of(new TestdataListEntity("a", v1, v2, new TestdataListValue("x")))));
        try (var scoreDirector =
                buildScoreDirector(TestdataListSolution.buildSolutionDescriptor(), false, valueRangeValidationEnabled)) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The value (x)")
                    .hasMessageContaining(OUTSIDE_OF_VALUE_RANGE_MESSAGE);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void setWorkingSolutionFailsOnListValueAssignedTwice(boolean valueRangeValidationEnabled) {
        // The value range is [v1, v2], but v1 is in both lists: counting gives 2 - 3 = -1.
        var v1 = new TestdataListValue("v1");
        var v2 = new TestdataListValue("v2");
        var solution = new TestdataListSolution();
        solution.setValueList(new ArrayList<>(List.of(v1, v2)));
        solution.setEntityList(
                new ArrayList<>(List.of(new TestdataListEntity("a", v1, v2), new TestdataListEntity("b", v1))));
        try (var scoreDirector =
                buildScoreDirector(TestdataListSolution.buildSolutionDescriptor(), false, valueRangeValidationEnabled)) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("more assigned values (3) than values in its value range (2)");
        }
    }

    @ParameterizedTest
    @CsvSource({
            "false, false",
            "false, true",
            "true, false",
            "true, true" })
    void validationDoesNotDependOnLookUp(boolean lookUpEnabled, boolean valueRangeValidationEnabled) {
        var solution = generateBasicSolutionWithValueOutsideOfValueRange();
        try (var scoreDirector =
                buildScoreDirector(TestdataSolution.buildSolutionDescriptor(), lookUpEnabled, valueRangeValidationEnabled)) {
            if (valueRangeValidationEnabled) {
                assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining(OUTSIDE_OF_VALUE_RANGE_MESSAGE);
            } else {
                assertThatCode(() -> scoreDirector.setWorkingSolution(solution))
                        .doesNotThrowAnyException();
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
            "false, false",
            "false, true",
            "true, false",
            "true, true" })
    void setWorkingSolutionFailsOnNullProblemFactCollection(boolean lookUpEnabled, boolean valueRangeValidationEnabled) {
        // With both disabled, nothing visits the problem facts; the null collection must still be detected.
        var solution = TestdataSolution.generateSolution(2, 2);
        solution.setValueList(null);
        try (var scoreDirector =
                buildScoreDirector(TestdataSolution.buildSolutionDescriptor(), lookUpEnabled, valueRangeValidationEnabled)) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("factCollectionProperty")
                    .hasMessageContaining("should never return null");
        }
    }

    // ************************************************************************
    // Derived score directors
    // ************************************************************************

    @ParameterizedTest
    @CsvSource({ "false", "true" })
    void partThreadScoreDirectorKeepsTheValidationOfTheParent(boolean valueRangeValidationEnabled) {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        try (var scoreDirector = buildScoreDirector(solutionDescriptor, true, valueRangeValidationEnabled);
                var childScoreDirector = scoreDirector.createChildThreadScoreDirector(ChildThreadType.PART_THREAD)) {
            var solution = generateBasicSolutionWithValueOutsideOfValueRange();
            if (valueRangeValidationEnabled) {
                assertThatThrownBy(() -> childScoreDirector.setWorkingSolution(solution))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining(OUTSIDE_OF_VALUE_RANGE_MESSAGE);
            } else {
                assertThatCode(() -> childScoreDirector.setWorkingSolution(solution))
                        .doesNotThrowAnyException();
            }
        }
    }

    @Test
    void moveThreadScoreDirectorDoesNotValidate() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        try (var scoreDirector = buildScoreDirector(solutionDescriptor, true, false)) {
            scoreDirector.setWorkingSolution(generateBasicSolutionWithValueOutsideOfValueRange());
            // The move thread works on a clone of the parent's working solution, which the parent validates.
            assertThatCode(() -> scoreDirector.createChildThreadScoreDirector(ChildThreadType.MOVE_THREAD).close())
                    .doesNotThrowAnyException();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void assertScoreFromScratchValidatesOnlyWhenAsked(boolean assertValueRange) {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        try (var scoreDirector = buildScoreDirector(solutionDescriptor, true, true)) {
            var solution = generateBasicSolutionWithValueOutsideOfValueRange();
            solution.setScore(SimpleScore.ZERO); // Matches the score calculator, so only the validation could fail.
            if (assertValueRange) {
                assertThatThrownBy(() -> scoreDirector.assertScoreFromScratch(solution, true))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("The value (x)")
                        .hasMessageContaining(OUTSIDE_OF_VALUE_RANGE_MESSAGE);
            } else {
                // As for the best solution, a clone of a working solution that was validated already.
                assertThatCode(() -> scoreDirector.assertScoreFromScratch(solution, false))
                        .doesNotThrowAnyException();
            }
        }
    }

    @ParameterizedTest
    @EnumSource(value = EnvironmentMode.class, names = { "PHASE_ASSERT", "STEP_ASSERT", "FULL_ASSERT" })
    void assertWorkingScoreFromScratchValidates(EnvironmentMode environmentMode) {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        // Validation is disabled to simulate a move that assigned a value outside of the value range
        // without notifying the score director, which bypasses the per-change checks of STEP_ASSERT and above.
        try (var scoreDirector = buildScoreDirector(solutionDescriptor, environmentMode, true, false)) {
            scoreDirector.setWorkingSolution(generateBasicSolutionWithValueOutsideOfValueRange());
            var score = scoreDirector.calculateScore();
            // The assertion from scratch checks the value ranges in every environment mode.
            assertThatThrownBy(() -> scoreDirector.assertWorkingScoreFromScratch(score, "step ended"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The value (x)")
                    .hasMessageContaining(OUTSIDE_OF_VALUE_RANGE_MESSAGE);
            assertThatThrownBy(() -> scoreDirector.assertPredictedScoreFromScratch(score, "move evaluated"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(OUTSIDE_OF_VALUE_RANGE_MESSAGE);
        }
    }

    // ************************************************************************
    // Solution validation disabled
    // ************************************************************************

    private static <Solution_> AbstractScoreDirector<Solution_, SimpleScore, ?>
            buildScoreDirectorWithoutSolutionValidation(SolutionDescriptor<Solution_> solutionDescriptor) {
        return new EasyScoreDirectorFactory<>(solutionDescriptor, solution -> SimpleScore.ZERO, EnvironmentMode.FULL_ASSERT)
                .createScoreDirectorBuilder()
                .withSolutionValidation(false)
                .build();
    }

    /**
     * The values are problem facts; an assigned code that is not in the value range gets a new value.
     */
    private static TestdataListSortableSolution generateListSortableSolution(List<String> valueRangeCodes,
            String... assignedCodes) {
        var valueList = new ArrayList<TestdataSortableValue>();
        for (var code : valueRangeCodes) {
            valueList.add(new TestdataSortableValue(code, 0));
        }
        var assignedList = new ArrayList<TestdataSortableValue>();
        for (var code : assignedCodes) {
            assignedList.add(valueList.stream()
                    .filter(value -> value.getCode().equals(code))
                    .findFirst()
                    .orElseGet(() -> new TestdataSortableValue(code, 0)));
        }
        var entity = new TestdataListSortableEntity("a", 0);
        entity.setValueList(assignedList);
        var solution = new TestdataListSortableSolution();
        solution.setValueList(valueList);
        solution.setEntityList(new ArrayList<>(List.of(entity)));
        return solution;
    }

    @ParameterizedTest
    @CsvSource({
            "'v1,v2', 'v1,v2,x', 0",
            "'v1', 'x', -1",
            "'v1,v2', 'x', -2",
    })
    void setWorkingSolutionWithoutSolutionValidationCountsUnassignedValues(String valueRangeCodes, String assignedCodes,
            int expectedInitScore) {
        var solution = generateListSortableSolution(List.of(valueRangeCodes.split(",")), assignedCodes.split(","));
        try (var scoreDirector = buildScoreDirectorWithoutSolutionValidation(buildListSortableSolutionDescriptor())) {
            scoreDirector.setWorkingSolution(solution);
            assertThat(scoreDirector.getWorkingInitScore()).isEqualTo(expectedInitScore);
        }
    }

    @Test
    void basicVariableChangeWithoutSolutionValidationDoesNotValidateValueRange() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        try (var scoreDirector = buildScoreDirectorWithoutSolutionValidation(solutionDescriptor)) {
            var solution = TestdataSolution.generateSolution(2, 1);
            scoreDirector.setWorkingSolution(solution);
            var entity = solution.getEntityList().get(0);
            var variableDescriptor = solutionDescriptor.getGenuineEntityDescriptors().iterator().next()
                    .getBasicVariableDescriptorList().get(0);
            scoreDirector.beforeVariableChanged(variableDescriptor, entity);
            entity.setValue(new TestdataValue("x"));
            assertThatCode(() -> scoreDirector.afterVariableChanged(variableDescriptor, entity))
                    .doesNotThrowAnyException();
        }
    }

    @Test
    void moveThreadScoreDirectorDoesNotValidateEntityTracking() {
        // A move thread only gets clones of a checked solution, so it does not check them again.
        var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
        try (var scoreDirector = buildScoreDirector(solutionDescriptor, false, true)) {
            scoreDirector.setWorkingSolution(TestdataListSolution.generateUninitializedSolution(2, 2));
            try (var childScoreDirector = scoreDirector.createChildThreadScoreDirector(ChildThreadType.MOVE_THREAD)) {
                assertThatCode(() -> childScoreDirector.setWorkingSolution(generateListSolutionWithValueOutsideOfValueRange()))
                        .doesNotThrowAnyException();
            }
        }
    }

    @Test
    void setWorkingSolutionWithoutSolutionValidationFailsOnEntityValueNotInSolution() {
        var solution = generateListSolutionWithValueOutsideOfValueRange();
        try (var scoreDirector = buildScoreDirectorWithoutSolutionValidation(TestdataListSolution.buildSolutionDescriptor())) {
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The value (x) of the planning variable (valueList) of the entity (a)")
                    .hasMessageContaining(ENTITY_NOT_IN_SOLUTION_MESSAGE);
        }
    }

    @Test
    void afterBasicVariableChangedValidatesInStepAssertAndAbove() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        try (var scoreDirector = buildScoreDirector(solutionDescriptor, EnvironmentMode.FULL_ASSERT, false, false)) {
            var solution = TestdataSolution.generateSolution(2, 1);
            scoreDirector.setWorkingSolution(solution);
            var entity = solution.getEntityList().get(0);
            var variableDescriptor = solutionDescriptor.getGenuineEntityDescriptors().iterator().next()
                    .getBasicVariableDescriptorList().get(0);
            scoreDirector.beforeVariableChanged(variableDescriptor, entity);
            entity.setValue(new TestdataValue("x"));
            assertThatThrownBy(() -> scoreDirector.afterVariableChanged(variableDescriptor, entity))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The value (x)")
                    .hasMessageContaining(OUTSIDE_OF_VALUE_RANGE_MESSAGE);
        }
    }

    // ************************************************************************
    // Problem fact changes
    // ************************************************************************

    @Test
    void unassignedCountFollowsAddedProblemFact() {
        // The value range is [v1, v2], both assigned; then v3 is added as a problem fact and assigned.
        var solutionDescriptor = buildListSortableSolutionDescriptor();
        var listVariableDescriptor = solutionDescriptor.getListVariableDescriptor();
        try (var scoreDirector = buildScoreDirector(solutionDescriptor, false, true)) {
            scoreDirector.setWorkingSolution(generateListSortableSolution(2, 2));
            var listVariableState = scoreDirector.getListVariableState(listVariableDescriptor);
            assertThat(listVariableState.getUnassignedCount()).isZero(); // Counts the value range: 2.

            var workingSolution = scoreDirector.getWorkingSolution();
            var v3 = new TestdataSortableValue("v3", 3);
            scoreDirector.beforeProblemFactAdded(v3);
            workingSolution.getValueList().add(v3);
            scoreDirector.afterProblemFactAdded(v3);
            assertThat(listVariableState.getUnassignedCount()).isOne();
            assertInitScore(scoreDirector, -1);

            var entity = workingSolution.getEntityList().get(0);
            scoreDirector.beforeListVariableChanged(listVariableDescriptor, entity, 2, 2);
            entity.getValueList().add(v3);
            scoreDirector.afterListVariableChanged(listVariableDescriptor, entity, 2, 3);
            assertThat(listVariableState.getUnassignedCount()).isZero();
        }
    }

    @Test
    void unassignedCountFollowsRemovedProblemFact() {
        // The value range is [v1, v2, v3], with v3 unassigned; then v3 is removed.
        var solutionDescriptor = buildListSortableSolutionDescriptor();
        try (var scoreDirector = buildScoreDirector(solutionDescriptor, false, true)) {
            scoreDirector.setWorkingSolution(generateListSortableSolution(3, 2));
            var listVariableState = scoreDirector.getListVariableState(solutionDescriptor.getListVariableDescriptor());
            assertThat(listVariableState.getUnassignedCount()).isOne(); // Counts the value range: 3.

            var workingSolution = scoreDirector.getWorkingSolution();
            var v3 = workingSolution.getValueList().get(2);
            scoreDirector.beforeProblemFactRemoved(v3);
            workingSolution.getValueList().remove(v3);
            scoreDirector.afterProblemFactRemoved(v3);
            assertThat(listVariableState.getUnassignedCount()).isZero();
            assertInitScore(scoreDirector, 0);
        }
    }

    @Test
    void unassignedCountFollowsChangedProblemProperty() {
        // The value range is [v1, v2], both assigned; then the solution's value list is replaced by [v1, v2, v3].
        var solutionDescriptor = buildListSortableSolutionDescriptor();
        try (var scoreDirector = buildScoreDirector(solutionDescriptor, false, true)) {
            scoreDirector.setWorkingSolution(generateListSortableSolution(2, 2));
            var listVariableState = scoreDirector.getListVariableState(solutionDescriptor.getListVariableDescriptor());
            assertThat(listVariableState.getUnassignedCount()).isZero(); // Counts the value range: 2.

            var workingSolution = scoreDirector.getWorkingSolution();
            var valueList = new ArrayList<>(workingSolution.getValueList());
            valueList.add(new TestdataSortableValue("v3", 3));
            scoreDirector.beforeProblemPropertyChanged(workingSolution);
            workingSolution.setValueList(valueList);
            scoreDirector.afterProblemPropertyChanged(workingSolution);
            assertThat(listVariableState.getUnassignedCount()).isOne();
            assertInitScore(scoreDirector, -1);
        }
    }

    // ************************************************************************
    // Entities in a problem fact collection
    // ************************************************************************

    /**
     * The entity e1 is assigned the value v1 of the solution's value range [v1],
     * and it is also held in the problem fact collection {@code List<Object> problemFacts}.
     */
    private static TestdataBasicVarSolution generateSolutionWithEntityInProblemFacts() {
        var v1 = new TestdataBasicVarValue("v1", Duration.ofHours(1));
        var e1 = new TestdataBasicVarEntity("e1", v1);
        return new TestdataBasicVarSolution(new ArrayList<>(List.of(e1)), new ArrayList<>(List.of(v1)),
                new ArrayList<>(List.of(e1)));
    }

    @Test
    void setWorkingSolutionFailsOnEntityInProblemFactCollectionOnFirstSolution() {
        // The problem fact collection is a List<Object>, so only its content shows the entity.
        try (var scoreDirector = buildScoreDirector(TestdataBasicVarSolution.buildSolutionDescriptor(), false, true)) {
            var solution = generateSolutionWithEntityInProblemFacts();
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(solution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(ENTITY_IN_PROBLEM_FACTS_MESSAGE);
        }
    }

    @Test
    void setWorkingSolutionFailsOnEntityInProblemFactCollectionOnNextSolution() {
        try (var scoreDirector = buildScoreDirector(TestdataBasicVarSolution.buildSolutionDescriptor(), false, true)) {
            var firstSolution = generateSolutionWithEntityInProblemFacts();
            firstSolution.setProblemFacts(new ArrayList<>());
            scoreDirector.setWorkingSolution(firstSolution);

            var secondSolution = generateSolutionWithEntityInProblemFacts();
            assertThatThrownBy(() -> scoreDirector.setWorkingSolution(secondSolution))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(ENTITY_IN_PROBLEM_FACTS_MESSAGE);
        }
    }

}
