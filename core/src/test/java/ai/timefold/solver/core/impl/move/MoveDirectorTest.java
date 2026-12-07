package ai.timefold.solver.core.impl.move;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import ai.timefold.solver.core.api.score.HardSoftScore;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.config.solver.EnvironmentMode;
import ai.timefold.solver.core.impl.domain.solution.descriptor.DefaultPlanningListVariableMetaModel;
import ai.timefold.solver.core.impl.domain.solution.descriptor.DefaultPlanningVariableMetaModel;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.domain.variable.ListVariableState;
import ai.timefold.solver.core.impl.domain.variable.descriptor.GenuineVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.supply.SupplyManager;
import ai.timefold.solver.core.impl.heuristic.selector.move.generic.RuinRecreateConstructionHeuristicPhase;
import ai.timefold.solver.core.impl.heuristic.selector.move.generic.RuinRecreateConstructionHeuristicPhaseBuilder;
import ai.timefold.solver.core.impl.heuristic.selector.move.generic.SelectorBasedRuinRecreateMove;
import ai.timefold.solver.core.impl.heuristic.selector.move.generic.list.SelectorBasedListAssignMove;
import ai.timefold.solver.core.impl.heuristic.selector.move.generic.list.ruin.SelectorBasedListRuinRecreateMove;
import ai.timefold.solver.core.impl.score.director.InnerScoreDirector;
import ai.timefold.solver.core.impl.score.director.easy.EasyScoreDirectorFactory;
import ai.timefold.solver.core.impl.score.director.stream.BavetConstraintStreamScoreDirector;
import ai.timefold.solver.core.impl.score.director.stream.BavetConstraintStreamScoreDirectorFactory;
import ai.timefold.solver.core.impl.solver.scope.SolverScope;
import ai.timefold.solver.core.preview.api.domain.metamodel.ElementPosition;
import ai.timefold.solver.core.preview.api.domain.metamodel.UnassignedElement;
import ai.timefold.solver.core.preview.api.move.Move;
import ai.timefold.solver.core.preview.api.move.builtin.Moves;
import ai.timefold.solver.core.testdomain.TestdataEntity;
import ai.timefold.solver.core.testdomain.TestdataSolution;
import ai.timefold.solver.core.testdomain.TestdataValue;
import ai.timefold.solver.core.testdomain.cascade.single.TestdataSingleCascadingEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.cascade.single.TestdataSingleCascadingEntity;
import ai.timefold.solver.core.testdomain.cascade.single.TestdataSingleCascadingSolution;
import ai.timefold.solver.core.testdomain.cascade.single.TestdataSingleCascadingValue;
import ai.timefold.solver.core.testdomain.inheritance.entity.single.baseannotated.classes.entityrange.TestdataEntityRangeBaseEntity;
import ai.timefold.solver.core.testdomain.inheritance.entity.single.baseannotated.classes.entityrange.TestdataEntityRangeChildEntity;
import ai.timefold.solver.core.testdomain.inheritance.entity.single.baseannotated.classes.entityrange.TestdataEntityRangeSolution;
import ai.timefold.solver.core.testdomain.inheritance.entity.single.baseannotated.classes.pinned.TestdataExtendedPinnedEntity;
import ai.timefold.solver.core.testdomain.inheritance.entity.single.baseannotated.classes.pinned.TestdataExtendedPinnedSolution;
import ai.timefold.solver.core.testdomain.list.TestdataListEntity;
import ai.timefold.solver.core.testdomain.list.TestdataListSolution;
import ai.timefold.solver.core.testdomain.list.TestdataListValue;
import ai.timefold.solver.core.testdomain.list.pinned.index.TestdataPinnedWithIndexListEntity;
import ai.timefold.solver.core.testdomain.list.pinned.index.TestdataPinnedWithIndexListSolution;
import ai.timefold.solver.core.testdomain.list.pinned.index.TestdataPinnedWithIndexListValue;
import ai.timefold.solver.core.testdomain.list.valuerange.pinned.TestdataListPinnedEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.pinned.TestdataListPinnedEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.mixed.singleentity.TestdataMixedEntity;
import ai.timefold.solver.core.testdomain.mixed.singleentity.TestdataMixedOtherValue;
import ai.timefold.solver.core.testdomain.mixed.singleentity.TestdataMixedSolution;
import ai.timefold.solver.core.testdomain.pinned.TestdataPinnedEntity;
import ai.timefold.solver.core.testdomain.pinned.TestdataPinnedSolution;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldConstraintProvider;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldEntity;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldSolution;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldValue;
import ai.timefold.solver.core.testdomain.unassignedvar.TestdataAllowsUnassignedEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.unassignedvar.TestdataAllowsUnassignedEntity;
import ai.timefold.solver.core.testdomain.unassignedvar.TestdataAllowsUnassignedSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.TestdataEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.TestdataEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.pinned.TestdataPinnedEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.pinned.TestdataPinnedEntityProvidingSolution;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class MoveDirectorTest {

    // ************************************************************************
    // Helper methods
    // ************************************************************************

    private BavetConstraintStreamScoreDirector<TestdataSolution, SimpleScore> buildScoreDirector(
            SolutionDescriptor<TestdataSolution> solutionDescriptor,
            TestdataSolution solution) {
        var f = new BavetConstraintStreamScoreDirectorFactory<TestdataSolution, SimpleScore>(solutionDescriptor,
                constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataEntity.class)
                        .filter(entity -> entity.getValue().getCode().equals("bad"))
                        .penalize(SimpleScore.ONE)
                        .asConstraint("Bad value") },
                EnvironmentMode.FULL_ASSERT);
        var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
        scoreDirector.setWorkingSolution(solution);
        scoreDirector.calculateScore();
        return scoreDirector;
    }

    // ************************************************************************
    // Reading and changing variables
    // ************************************************************************

    @Test
    void readBasicVariable() {
        var solutionMetaModel = TestdataSolution.buildSolutionDescriptor().getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var mockScoreDirector = mock(InnerScoreDirector.class);
        var moveDirector = new MoveDirector<TestdataSolution, SimpleScore>(mockScoreDirector);
        var expectedValue = new TestdataValue("value");
        var actualValue = moveDirector.getValue(variableMetaModel, new TestdataEntity("A", expectedValue));
        assertThat(actualValue).isEqualTo(expectedValue);
    }

    @Test
    void readListVariable() {
        var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                .listVariable("valueList", TestdataListValue.class);

        var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
        var moveDirector = new MoveDirector<>(mockScoreDirector);
        var expectedValue1 = new TestdataListValue("value1");
        var expectedValue2 = new TestdataListValue("value2");

        var entity = new TestdataListEntity("A", expectedValue1, expectedValue2);
        var actualValue1 = moveDirector.getValueAtIndex(variableMetaModel, entity, 0);
        assertThat(actualValue1).isEqualTo(expectedValue1);

        var expectedLocation = ElementPosition.of(entity, 1);
        var state = mock(ListVariableState.class);
        when(state.getElementPosition(expectedValue2)).thenReturn(expectedLocation);
        when(mockScoreDirector.getListVariableState(any())).thenReturn(state);
        var actualPosition = moveDirector.getPositionOf(variableMetaModel, expectedValue2);
        assertThat(actualPosition).isEqualTo(expectedLocation);
    }

    @Test
    void changeVariable() {
        var solutionMetaModel = TestdataSolution.buildSolutionDescriptor().getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);
        var variableDescriptor =
                ((DefaultPlanningVariableMetaModel<TestdataSolution, TestdataEntity, TestdataValue>) variableMetaModel)
                        .variableDescriptor();

        var originalValue = new TestdataValue("value");
        var entity = new TestdataEntity("A", originalValue);
        var newValue = new TestdataValue("newValue");

        // Run a change and undo it.
        var mockScoreDirector = (InnerScoreDirector<TestdataSolution, ?>) mock(InnerScoreDirector.class);
        var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
        moveDirector.changeVariable(variableMetaModel, entity, newValue);
        assertThat(entity.getValue()).isEqualTo(newValue);
        verify(mockScoreDirector).beforeVariableChanged(variableDescriptor, entity);
        verify(mockScoreDirector).afterVariableChanged(variableDescriptor, entity);
        reset(mockScoreDirector);
        moveDirector.close();

        assertThat(entity.getValue()).isEqualTo(originalValue);
        verify(mockScoreDirector).beforeVariableChanged(variableDescriptor, entity);
        verify(mockScoreDirector).afterVariableChanged(variableDescriptor, entity);
    }

    @Test
    void lookUpWorkingObject() {
        var mockScoreDirector = mock(InnerScoreDirector.class);
        when(mockScoreDirector.lookUpWorkingObject(any(TestdataValue.class))).thenAnswer(invocation -> {
            var value = (TestdataValue) invocation.getArgument(0);
            return new TestdataValue(value.getCode());
        });
        var moveDirector = new MoveDirector<TestdataSolution, SimpleScore>(mockScoreDirector);

        var expectedValue = new TestdataValue("value");
        var actualValue = moveDirector.lookUpWorkingObject(expectedValue);
        assertSoftly(softly -> {
            softly.assertThat(actualValue).isNotSameAs(expectedValue);
            softly.assertThat(actualValue.getCode()).isEqualTo(expectedValue.getCode());
        });
    }

    // ************************************************************************
    // Built-in move operations
    // ************************************************************************

    @Nested
    class ValueAssignment {

        @Test
        void assignValueAndSetInMiddle() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var unassignedValue = new TestdataListValue("unassignedValue");
            var entity = new TestdataListEntity("A", value1, value2, value3);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, value3, unassignedValue));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign unassignedValue to index 1,
            // replacing value2 which becomes unassigned.
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValueAndSet(variableMetaModel, unassignedValue, entity, 1);
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, unassignedValue, value3);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isInstanceOf(UnassignedElement.class);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isEqualTo(ElementPosition.of(entity, 1));
            });

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isInstanceOf(UnassignedElement.class);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 1));
            });
        }

        @Test
        void assignValueAndSetAtStart() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var unassignedValue = new TestdataListValue("unassignedValue");
            var entity = new TestdataListEntity("A", value1, value2);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, unassignedValue));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign unassignedValue to index 0,
            // replacing value1 which becomes unassigned.
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValueAndSet(variableMetaModel, unassignedValue, entity, 0);
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(unassignedValue, value2);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value1))
                        .isInstanceOf(UnassignedElement.class);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isEqualTo(ElementPosition.of(entity, 0));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 1));
            });

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value1))
                        .isEqualTo(ElementPosition.of(entity, 0));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 1));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValueAndSetAtEnd() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var unassignedValue = new TestdataListValue("unassignedValue");
            var entity = new TestdataListEntity("A", value1, value2);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, unassignedValue));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign unassignedValue to index 2 (which equals the list size),
            // which delegates to assignValueAndInsert.
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValueAndSet(variableMetaModel, unassignedValue, entity, 2);
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2, unassignedValue);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isEqualTo(ElementPosition.of(entity, 2));
            });

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValueAndSetOnEmptyList() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var unassignedValue = new TestdataListValue("unassignedValue");
            var entity = new TestdataListEntity("A");
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(unassignedValue));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign to empty list at index 0,
            // which delegates to assignValueAndInsert.
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValueAndSet(variableMetaModel, unassignedValue, entity, 0);
            assertThat(entity.getValueList()).containsExactly(unassignedValue);

            // Undo it.
            moveDirector.close();
            assertThat(entity.getValueList()).isEmpty();
        }

        @Test
        void assignValueAndAddToEmptyList() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var unassignedValue = new TestdataListValue("unassignedValue");
            var entity = new TestdataListEntity("A");
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(unassignedValue));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign unassignedValue to empty list at index 0.
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValueAndAdd(variableMetaModel, unassignedValue, entity, 0);
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(unassignedValue);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isEqualTo(ElementPosition.of(entity, 0));
            });

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).isEmpty();
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValueAndAddAtStart() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var unassignedValue = new TestdataListValue("unassignedValue");
            var entity = new TestdataListEntity("A", value1, value2);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, unassignedValue));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign unassignedValue to index 0,
            // shifting value1 and value2 to the right.
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValueAndAdd(variableMetaModel, unassignedValue, entity, 0);
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(unassignedValue, value1, value2);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isEqualTo(ElementPosition.of(entity, 0));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value1))
                        .isEqualTo(ElementPosition.of(entity, 1));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 2));
            });

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value1))
                        .isEqualTo(ElementPosition.of(entity, 0));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 1));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValueAndAddInMiddle() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var unassignedValue = new TestdataListValue("unassignedValue");
            var entity = new TestdataListEntity("A", value1, value2, value3);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, value3, unassignedValue));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign unassignedValue to index 1,
            // shifting value2 and value3 to the right.
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValueAndAdd(variableMetaModel, unassignedValue, entity, 1);
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, unassignedValue, value2, value3);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isEqualTo(ElementPosition.of(entity, 1));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 2));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value3))
                        .isEqualTo(ElementPosition.of(entity, 3));
            });

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value1))
                        .isEqualTo(ElementPosition.of(entity, 0));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 1));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value3))
                        .isEqualTo(ElementPosition.of(entity, 2));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValueAndAddAtEnd() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var unassignedValue = new TestdataListValue("unassignedValue");
            var entity = new TestdataListEntity("A", value1, value2);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, unassignedValue));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign unassignedValue to index 2 (end of the list).
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValueAndAdd(variableMetaModel, unassignedValue, entity, 2);
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2, unassignedValue);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isEqualTo(ElementPosition.of(entity, 2));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value1))
                        .isEqualTo(ElementPosition.of(entity, 0));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 1));
            });

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassignedValue))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValueAndAddFailsWhenValueAlreadyAssigned() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var entity = new TestdataListEntity("A", value1, value2);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            // Try to assign value1 which is already assigned - should fail.
            assertThatThrownBy(() -> moveDirector.assignValueAndAdd(variableMetaModel, value1, entity, 1))
                    .isInstanceOf(IllegalStateException.class);
            moveDirector.close();
        }

        @Test
        void assignValuesAndAddToEmptyList() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var unassigned1 = new TestdataListValue("unassigned1");
            var unassigned2 = new TestdataListValue("unassigned2");
            var entity = new TestdataListEntity("A");
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(unassigned1, unassigned2));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValuesAndAdd(variableMetaModel, List.of(unassigned1, unassigned2), entity, 0);
            assertThat(entity.getValueList()).containsExactly(unassigned1, unassigned2);

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).isEmpty();
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassigned1))
                        .isInstanceOf(UnassignedElement.class);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassigned2))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValuesAndAddAtStart() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var unassigned1 = new TestdataListValue("unassigned1");
            var unassigned2 = new TestdataListValue("unassigned2");
            var entity = new TestdataListEntity("A", value1, value2);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, unassigned1, unassigned2));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign two unassigned values at index 0,
            // shifting value1 and value2 to the right.
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValuesAndAdd(variableMetaModel, List.of(unassigned1, unassigned2), entity, 0);
            assertThat(entity.getValueList()).containsExactly(unassigned1, unassigned2, value1, value2);

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value1))
                        .isEqualTo(ElementPosition.of(entity, 0));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 1));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassigned1))
                        .isInstanceOf(UnassignedElement.class);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassigned2))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValuesAndAddInMiddle() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var unassigned1 = new TestdataListValue("unassigned1");
            var unassigned2 = new TestdataListValue("unassigned2");
            var entity = new TestdataListEntity("A", value1, value2, value3);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, value3, unassigned1, unassigned2));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign two unassigned values at index 1,
            // shifting value2 and value3 to the right.
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValuesAndAdd(variableMetaModel, List.of(unassigned1, unassigned2), entity, 1);
            assertThat(entity.getValueList())
                    .containsExactly(value1, unassigned1, unassigned2, value2, value3);

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value1))
                        .isEqualTo(ElementPosition.of(entity, 0));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value2))
                        .isEqualTo(ElementPosition.of(entity, 1));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, value3))
                        .isEqualTo(ElementPosition.of(entity, 2));
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassigned1))
                        .isInstanceOf(UnassignedElement.class);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassigned2))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValuesAndAddAtEnd() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var unassigned1 = new TestdataListValue("unassigned1");
            var unassigned2 = new TestdataListValue("unassigned2");
            var entity = new TestdataListEntity("A", value1, value2);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, unassigned1, unassigned2));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            // Assign two unassigned values at the end (index 2).
            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            moveDirector.assignValuesAndAdd(variableMetaModel, List.of(unassigned1, unassigned2), entity, 2);
            assertThat(entity.getValueList()).containsExactly(value1, value2, unassigned1, unassigned2);

            // Undo it.
            moveDirector.close();
            assertSoftly(softly -> {
                softly.assertThat(entity.getValueList()).containsExactly(value1, value2);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassigned1))
                        .isInstanceOf(UnassignedElement.class);
                softly.assertThat(moveDirector.getPositionOf(variableMetaModel, unassigned2))
                        .isInstanceOf(UnassignedElement.class);
            });
        }

        @Test
        void assignValuesAndAddFailsWhenValueAlreadyAssigned() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var unassigned1 = new TestdataListValue("unassigned1");
            var entity = new TestdataListEntity("A", value1, value2);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2, unassigned1));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            // Try to assign a list containing value1 (already assigned) - should fail.
            assertThatThrownBy(
                    () -> moveDirector.assignValuesAndAdd(variableMetaModel, List.of(value1, unassigned1), entity, 1))
                    .isInstanceOf(IllegalStateException.class);
            moveDirector.close();
        }

        @Test
        void assignValueAndSetFailsWhenValueAlreadyAssigned() {
            var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
            var solutionMetaModel = solutionDescriptor.getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var entity = new TestdataListEntity("A", value1, value2);
            var solution = new TestdataListSolution();
            solution.setEntityList(List.of(entity));
            solution.setValueList(List.of(value1, value2));
            SolutionManager.updateShadowVariables(solution);

            var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                    constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                            .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                    EnvironmentMode.FULL_ASSERT);
            var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
            scoreDirector.setWorkingSolution(solution);
            scoreDirector.calculateScore();

            var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
            // Try to assign value1 which is already assigned - should fail.
            assertThatThrownBy(() -> moveDirector.assignValueAndSet(variableMetaModel, value1, entity, 1))
                    .isInstanceOf(IllegalStateException.class);
            moveDirector.close();
        }

    }

    @Nested
    class Pinning {

        @Test
        void getFirstUnpinnedIndexDefaultsToZero() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entity = new TestdataListEntity("A", new TestdataListValue("value1"), new TestdataListValue("value2"));

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThat(moveDirector.getFirstUnpinnedIndex(variableMetaModel, entity)).isZero();
        }

        @Test
        void getFirstUnpinnedIndexReadsPlanningPinToIndex() {
            var solutionMetaModel = TestdataPinnedWithIndexListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataPinnedWithIndexListEntity.class)
                    .listVariable("valueList", TestdataPinnedWithIndexListValue.class);
            var value1 = new TestdataPinnedWithIndexListValue("value1");
            var value2 = new TestdataPinnedWithIndexListValue("value2");
            var value3 = new TestdataPinnedWithIndexListValue("value3");
            var entity = new TestdataPinnedWithIndexListEntity("A", value1, value2, value3);
            entity.setPinIndex(2);

            var mockScoreDirector =
                    (InnerScoreDirector<TestdataPinnedWithIndexListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThat(moveDirector.getFirstUnpinnedIndex(variableMetaModel, entity)).isEqualTo(2);
        }

    }

    @Nested
    class ValueMove {

        @Test
        void moveValueInList() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var expectedValue1 = new TestdataListValue("value1");
            var expectedValue2 = new TestdataListValue("value2");
            var expectedValue3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", expectedValue1, expectedValue2, expectedValue3);

            // Move value from last to first position.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.moveValueInList(variableMetaModel, entity, 2, 0);
            assertThat(entity.getValueList()).containsExactly(expectedValue3, expectedValue1, expectedValue2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(expectedValue1, expectedValue2, expectedValue3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);
            reset(mockScoreDirector);

            // Move value from last to second position.
            moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.moveValueInList(variableMetaModel, entity, 2, 1);
            assertThat(entity.getValueList()).containsExactly(expectedValue1, expectedValue3, expectedValue2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(expectedValue1, expectedValue2, expectedValue3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 3);
        }

        @Test
        void moveValueInListToEnd() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var expectedValue1 = new TestdataListValue("value1");
            var expectedValue2 = new TestdataListValue("value2");
            var expectedValue3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", expectedValue1, expectedValue2, expectedValue3);

            // Move value from first position to the end
            // (after removing, destination index is 2).
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.moveValueInList(variableMetaModel, entity, 0, 2);
            assertThat(entity.getValueList()).containsExactly(expectedValue2, expectedValue3, expectedValue1);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(expectedValue1, expectedValue2, expectedValue3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);
        }

        @Test
        void shiftValueRight() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var value4 = new TestdataListValue("value4");
            var entity = new TestdataListEntity("A", value1, value2, value3, value4);

            // Shift value2 (index 1) right by 2 positions,
            // so it ends up at index 3.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var shiftedValue = moveDirector.shiftValue(variableMetaModel, entity, 1, 2);
            assertThat(shiftedValue).isEqualTo(value2);
            assertThat(entity.getValueList()).containsExactly(value1, value3, value4, value2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 4);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 4);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3, value4);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 4);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 4);
        }

        @Test
        void shiftValueRightByOne() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", value1, value2, value3);

            // Shift value1 (index 0) right by 1 position,
            // so it ends up at index 1.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var shiftedValue = moveDirector.shiftValue(variableMetaModel, entity, 0, 1);
            assertThat(shiftedValue).isEqualTo(value1);
            assertThat(entity.getValueList()).containsExactly(value2, value1, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 2);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 2);
        }

        @Test
        void shiftValueLeft() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var value4 = new TestdataListValue("value4");
            var entity = new TestdataListEntity("A", value1, value2, value3, value4);

            // Shift value3 (index 2) left by 2 positions,
            // so it ends up at index 0.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var shiftedValue = moveDirector.shiftValue(variableMetaModel, entity, 2, -2);
            assertThat(shiftedValue).isEqualTo(value3);
            assertThat(entity.getValueList()).containsExactly(value3, value1, value2, value4);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3, value4);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);
        }

        @Test
        void shiftValueLeftByOne() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", value1, value2, value3);

            // Shift value3 (index 2) left by 1 position,
            // so it ends up at index 1.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var shiftedValue = moveDirector.shiftValue(variableMetaModel, entity, 2, -1);
            assertThat(shiftedValue).isEqualTo(value3);
            assertThat(entity.getValueList()).containsExactly(value1, value3, value2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 3);
        }

        @Test
        void shiftValueToEnd() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", value1, value2, value3);

            // Shift value1 (index 0) right by 2 positions to the end of the list.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var shiftedValue = moveDirector.shiftValue(variableMetaModel, entity, 0, 2);
            assertThat(shiftedValue).isEqualTo(value1);
            assertThat(entity.getValueList()).containsExactly(value2, value3, value1);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);
        }

        @Test
        void shiftValueZeroOffsetFails() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var entity = new TestdataListEntity("A", value1);

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(() -> moveDirector.shiftValue(variableMetaModel, entity, 0, 0))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("offset (0) must not be zero");
        }

        @Test
        void moveValueBetweenLists() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var expectedValueA1 = new TestdataListValue("valueA1");
            var expectedValueA2 = new TestdataListValue("valueA2");
            var expectedValueA3 = new TestdataListValue("valueA3");
            var entityA = new TestdataListEntity("A", expectedValueA1, expectedValueA2, expectedValueA3);
            var expectedValueB1 = new TestdataListValue("valueB1");
            var expectedValueB2 = new TestdataListValue("valueB2");
            var expectedValueB3 = new TestdataListValue("valueB3");
            var entityB = new TestdataListEntity("B", expectedValueB1, expectedValueB2, expectedValueB3);

            // Move between second and last position.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.moveValueBetweenLists(variableMetaModel, entityA, 1, entityB, 2);
            assertThat(entityA.getValueList()).containsExactly(expectedValueA1, expectedValueA3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 1);
            assertThat(entityB.getValueList()).containsExactly(expectedValueB1, expectedValueB2, expectedValueA2,
                    expectedValueB3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 2, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 2, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(expectedValueA1, expectedValueA2, expectedValueA3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 2, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 2, 2);
            assertThat(entityB.getValueList()).containsExactly(expectedValueB1, expectedValueB2, expectedValueB3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 1);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 2);
        }

        @Test
        void moveValueBetweenListsToEnd() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var expectedValueA1 = new TestdataListValue("valueA1");
            var expectedValueA2 = new TestdataListValue("valueA2");
            var expectedValueA3 = new TestdataListValue("valueA3");
            var entityA = new TestdataListEntity("A", expectedValueA1, expectedValueA2, expectedValueA3);
            var expectedValueB1 = new TestdataListValue("valueB1");
            var expectedValueB2 = new TestdataListValue("valueB2");
            var expectedValueB3 = new TestdataListValue("valueB3");
            var entityB = new TestdataListEntity("B", expectedValueB1, expectedValueB2, expectedValueB3);

            // Move from entityA to the end of entityB.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.moveValueBetweenLists(variableMetaModel, entityA, 1, entityB, 3);
            assertThat(entityA.getValueList()).containsExactly(expectedValueA1, expectedValueA3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 1);
            assertThat(entityB.getValueList()).containsExactly(expectedValueB1, expectedValueB2, expectedValueB3,
                    expectedValueA2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 3, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 3, 4);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(expectedValueA1, expectedValueA2, expectedValueA3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 3, 4);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 3, 3);
            assertThat(entityB.getValueList()).containsExactly(expectedValueB1, expectedValueB2, expectedValueB3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 1);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 2);
        }

        @Test
        void moveValueToEmptyList() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var expectedValueA1 = new TestdataListValue("valueA1");
            var expectedValueA2 = new TestdataListValue("valueA2");
            var entityA = new TestdataListEntity("A", expectedValueA1, expectedValueA2);
            var entityB = new TestdataListEntity("B");

            // Move from entityA to the empty entityB.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.moveValueBetweenLists(variableMetaModel, entityA, 0, entityB, 0);
            assertThat(entityA.getValueList()).containsExactly(expectedValueA2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 0, 1);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 0, 0);
            assertThat(entityB.getValueList()).containsExactly(expectedValueA1);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 0, 0);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 0, 1);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(expectedValueA1, expectedValueA2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 0, 1);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 0, 0);
            assertThat(entityB.getValueList()).isEmpty();
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 0, 0);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 0, 1);
        }

        @Test
        void moveValueInListAdjacentSwap() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", value1, value2, value3);

            // Move by one step forward
            // (distance=1, triggers swap path in moveInList).
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var moved = moveDirector.moveValueInList(variableMetaModel, entity, 0, 1);
            assertThat(moved).isSameAs(value1);
            assertThat(entity.getValueList()).containsExactly(value2, value1, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 2);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 2);
        }

        @Test
        void moveValueInListRotate() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            // 17 values: distance=2, 2*8=16 < 17-0=17,
            // triggering the rotate path in moveInList.
            var values = new TestdataListValue[17];
            for (var i = 0; i < 17; i++) {
                values[i] = new TestdataListValue("value" + (i + 1));
            }
            var entity = new TestdataListEntity("A", values);

            // Move forward: from index 0 to index 2
            // (rotate left on subList(0, 3)).
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var moved = moveDirector.moveValueInList(variableMetaModel, entity, 0, 2);
            assertThat(moved).isSameAs(values[0]);
            assertThat(entity.getValueList()).containsExactly(values[1], values[2], values[0],
                    values[3], values[4], values[5], values[6], values[7], values[8],
                    values[9], values[10], values[11], values[12], values[13], values[14], values[15], values[16]);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(values);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);
            reset(mockScoreDirector);

            // Move backward: from index 2 to index 0
            // (rotate right on subList(0, 3)).
            moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moved = moveDirector.moveValueInList(variableMetaModel, entity, 2, 0);
            assertThat(moved).isSameAs(values[2]);
            assertThat(entity.getValueList()).containsExactly(values[2], values[0], values[1],
                    values[3], values[4], values[5], values[6], values[7], values[8],
                    values[9], values[10], values[11], values[12], values[13], values[14], values[15], values[16]);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(values);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);
        }

    }

    @Nested
    class SubListMove {

        @Test
        void moveValuesInListForward() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var value4 = new TestdataListValue("value4");
            var value5 = new TestdataListValue("value5");
            var entity = new TestdataListEntity("A", value1, value2, value3, value4, value5);

            // Move the span [1, 3)
            // (value2, value3) to the end of the (post-removal) list.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var movedValues = moveDirector.moveValuesInList(variableMetaModel, entity, 1, 3, 3, false);
            assertThat(movedValues).containsExactly(value2, value3);
            assertThat(entity.getValueList()).containsExactly(value1, value4, value5, value2, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 5);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 5);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3, value4, value5);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 5);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 5);
        }

        @Test
        void moveValuesInListBackwardReversing() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var value4 = new TestdataListValue("value4");
            var value5 = new TestdataListValue("value5");
            var entity = new TestdataListEntity("A", value1, value2, value3, value4, value5);

            // Move the span [3, 5)
            // (value4, value5) to the start of the list, reversed.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var movedValues = moveDirector.moveValuesInList(variableMetaModel, entity, 3, 5, 0, true);
            assertThat(movedValues).containsExactly(value5, value4);
            assertThat(entity.getValueList()).containsExactly(value5, value4, value1, value2, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 5);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 5);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3, value4, value5);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 5);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 5);
        }

        @Test
        void moveValuesInListThrowsOnEmptySpan() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entity = new TestdataListEntity("A", new TestdataListValue("value1"), new TestdataListValue("value2"));

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(() -> moveDirector.moveValuesInList(variableMetaModel, entity, 1, 1, 0, false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("toIndex (1)")
                    .hasMessageContaining("fromIndex (1)");
        }

        @Test
        void moveValuesInListThrowsOnDestinationIndexOutOfBounds() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", value1, value2, value3);

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            // The span [0, 1) has length 1; after its removal the list has 2 elements,
            // so the only valid destinationIndex values are 0, 1 and 2.
            assertThatThrownBy(() -> moveDirector.moveValuesInList(variableMetaModel, entity, 0, 1, 3, false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("destinationIndex (3)");
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
            verifyNoInteractions(mockScoreDirector);
        }

        @Test
        void moveValuesBetweenLists() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var valueA1 = new TestdataListValue("valueA1");
            var valueA2 = new TestdataListValue("valueA2");
            var valueA3 = new TestdataListValue("valueA3");
            var valueA4 = new TestdataListValue("valueA4");
            var entityA = new TestdataListEntity("A", valueA1, valueA2, valueA3, valueA4);
            var valueB1 = new TestdataListValue("valueB1");
            var valueB2 = new TestdataListValue("valueB2");
            var valueB3 = new TestdataListValue("valueB3");
            var entityB = new TestdataListEntity("B", valueB1, valueB2, valueB3);

            // Move the span [1, 3)
            // (valueA2, valueA3) from A into B at index 1.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var movedValues = moveDirector.moveValuesBetweenLists(variableMetaModel, entityA, 1, 3, entityB, 1, false);
            assertThat(movedValues).containsExactly(valueA2, valueA3);
            assertThat(entityA.getValueList()).containsExactly(valueA1, valueA4);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 1);
            assertThat(entityB.getValueList()).containsExactly(valueB1, valueA2, valueA3, valueB2, valueB3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 1, 1);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 1, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(valueA1, valueA2, valueA3, valueA4);
            assertThat(entityB.getValueList()).containsExactly(valueB1, valueB2, valueB3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 1, 1);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 1);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 3);
        }

        @Test
        void moveValuesBetweenListsReversingToEnd() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var valueA1 = new TestdataListValue("valueA1");
            var valueA2 = new TestdataListValue("valueA2");
            var valueA3 = new TestdataListValue("valueA3");
            var entityA = new TestdataListEntity("A", valueA1, valueA2, valueA3);
            var valueB1 = new TestdataListValue("valueB1");
            var valueB2 = new TestdataListValue("valueB2");
            var entityB = new TestdataListEntity("B", valueB1, valueB2);

            // Move the span [0, 2)
            // (valueA1, valueA2) from A to the end of B, reversed.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var movedValues = moveDirector.moveValuesBetweenLists(variableMetaModel, entityA, 0, 2, entityB, 2, true);
            assertThat(movedValues).containsExactly(valueA2, valueA1);
            assertThat(entityA.getValueList()).containsExactly(valueA3);
            assertThat(entityB.getValueList()).containsExactly(valueB1, valueB2, valueA2, valueA1);

            // Undo it.
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(valueA1, valueA2, valueA3);
            assertThat(entityB.getValueList()).containsExactly(valueB1, valueB2);
        }

        @Test
        void moveValuesBetweenListsThrowsOnSameEntity() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entity = new TestdataListEntity("A", new TestdataListValue("value1"), new TestdataListValue("value2"));

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(() -> moveDirector.moveValuesBetweenLists(variableMetaModel, entity, 0, 1, entity, 0, false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("must be different");
        }

        @Test
        void moveValuesBetweenListsThrowsOnDestinationIndexOutOfBounds() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var valueA1 = new TestdataListValue("valueA1");
            var entityA = new TestdataListEntity("A", valueA1);
            var valueB1 = new TestdataListValue("valueB1");
            var entityB = new TestdataListEntity("B", valueB1);

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            // entityB's list has 1 element,
            // so the only valid destinationIndex values are 0 and 1.
            assertThatThrownBy(
                    () -> moveDirector.moveValuesBetweenLists(variableMetaModel, entityA, 0, 1, entityB, 2, false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("destinationIndex (2)");
            assertThat(entityA.getValueList()).containsExactly(valueA1);
            assertThat(entityB.getValueList()).containsExactly(valueB1);
            verifyNoInteractions(mockScoreDirector);
        }

        @Test
        void moveValuesBetweenListsThrowsOnEmptySpan() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entityA = new TestdataListEntity("A", new TestdataListValue("value1"));
            var entityB = new TestdataListEntity("B", new TestdataListValue("value2"));

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(
                    () -> moveDirector.moveValuesBetweenLists(variableMetaModel, entityA, 1, 1, entityB, 0, false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("toIndex (1)")
                    .hasMessageContaining("fromIndex (1)");
        }

    }

    @Nested
    class ValueSwap {

        @Test
        void swapValuesInList() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var expectedValue1 = new TestdataListValue("value1");
            var expectedValue2 = new TestdataListValue("value2");
            var expectedValue3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", expectedValue1, expectedValue2, expectedValue3);

            // Swap between first and last position.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.swapValuesInList(variableMetaModel, entity, 0, 2);
            assertThat(entity.getValueList()).containsExactly(expectedValue3, expectedValue2, expectedValue1);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(expectedValue1, expectedValue2, expectedValue3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);
            reset(mockScoreDirector);

            // Swap between second and last position.
            moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.swapValuesInList(variableMetaModel, entity, 2, 1); // Intentionally testing reverse order.
            assertThat(entity.getValueList()).containsExactly(expectedValue1, expectedValue3, expectedValue2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 3);
            reset(mockScoreDirector);
            moveDirector.close();

            assertThat(entity.getValueList()).containsExactly(expectedValue1, expectedValue2, expectedValue3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 3);
        }

        @Test
        void swapAdjacentValuesInList() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var expectedValue1 = new TestdataListValue("value1");
            var expectedValue2 = new TestdataListValue("value2");
            var expectedValue3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", expectedValue1, expectedValue2, expectedValue3);

            // Swap adjacent values (first and second).
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.swapValuesInList(variableMetaModel, entity, 0, 1);
            assertThat(entity.getValueList()).containsExactly(expectedValue2, expectedValue1, expectedValue3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 2);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(expectedValue1, expectedValue2, expectedValue3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 2);
        }

        @Test
        void swapValuesBetweenLists() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var expectedValueA1 = new TestdataListValue("valueA1");
            var expectedValueA2 = new TestdataListValue("valueA2");
            var expectedValueA3 = new TestdataListValue("valueA3");
            var entityA = new TestdataListEntity("A", expectedValueA1, expectedValueA2, expectedValueA3);
            var expectedValueB1 = new TestdataListValue("valueB1");
            var expectedValueB2 = new TestdataListValue("valueB2");
            var expectedValueB3 = new TestdataListValue("valueB3");
            var entityB = new TestdataListEntity("B", expectedValueB1, expectedValueB2, expectedValueB3);

            // Swap between second and last position.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.swapValuesBetweenLists(variableMetaModel, entityA, 1, entityB, 2);
            assertThat(entityA.getValueList()).containsExactly(expectedValueA1, expectedValueB3, expectedValueA3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 2);
            assertThat(entityB.getValueList()).containsExactly(expectedValueB1, expectedValueB2, expectedValueA2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 2, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 2, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(expectedValueA1, expectedValueA2, expectedValueA3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 2, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 2, 3);
            assertThat(entityB.getValueList()).containsExactly(expectedValueB1, expectedValueB2, expectedValueB3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 2);
        }

        @Test
        void swapFirstAndLastValuesBetweenLists() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var expectedValueA1 = new TestdataListValue("valueA1");
            var expectedValueA2 = new TestdataListValue("valueA2");
            var entityA = new TestdataListEntity("A", expectedValueA1, expectedValueA2);
            var expectedValueB1 = new TestdataListValue("valueB1");
            var expectedValueB2 = new TestdataListValue("valueB2");
            var expectedValueB3 = new TestdataListValue("valueB3");
            var entityB = new TestdataListEntity("B", expectedValueB1, expectedValueB2, expectedValueB3);

            // Swap first element of entityA with last element of entityB.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.swapValuesBetweenLists(variableMetaModel, entityA, 0, entityB, 2);
            assertThat(entityA.getValueList()).containsExactly(expectedValueB3, expectedValueA2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 0, 1);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 0, 1);
            assertThat(entityB.getValueList()).containsExactly(expectedValueB1, expectedValueB2, expectedValueA1);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 2, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 2, 3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(expectedValueA1, expectedValueA2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 2, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 2, 3);
            assertThat(entityB.getValueList()).containsExactly(expectedValueB1, expectedValueB2, expectedValueB3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 0, 1);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 0, 1);
        }

    }

    @Nested
    class SubListSwap {

        @Test
        void swapValuesInListNonAdjacent() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var value4 = new TestdataListValue("value4");
            var value5 = new TestdataListValue("value5");
            var value6 = new TestdataListValue("value6");
            var entity = new TestdataListEntity("A", value1, value2, value3, value4, value5, value6);

            // Swap the span [1, 3) (value2, value3) with the span [4, 6) (value5, value6).
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.swapValuesInList(variableMetaModel, entity, 1, 3, 4, 6, false);
            assertThat(entity.getValueList()).containsExactly(value1, value5, value6, value4, value2, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 6);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 6);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3, value4, value5, value6);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 6);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 6);
        }

        @Test
        void swapValuesInListAdjacent() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var value4 = new TestdataListValue("value4");
            var value5 = new TestdataListValue("value5");
            var entity = new TestdataListEntity("A", value1, value2, value3, value4, value5);

            // Swap the touching spans [0, 2) (value1, value2) and [2, 4) (value3, value4).
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.swapValuesInList(variableMetaModel, entity, 0, 2, 2, 4, false);
            assertThat(entity.getValueList()).containsExactly(value3, value4, value1, value2, value5);

            // Undo it.
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3, value4, value5);
        }

        @Test
        void swapValuesInListReversing() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var value4 = new TestdataListValue("value4");
            var value5 = new TestdataListValue("value5");
            var value6 = new TestdataListValue("value6");
            var entity = new TestdataListEntity("A", value1, value2, value3, value4, value5, value6);

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.swapValuesInList(variableMetaModel, entity, 1, 3, 4, 6, true);
            assertThat(entity.getValueList()).containsExactly(value1, value6, value5, value4, value3, value2);

            // Undo it.
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3, value4, value5, value6);
        }

        @Test
        void swapValuesInListThrowsWhenSpansOutOfOrder() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var values = new TestdataListValue[5];
            for (var i = 0; i < 5; i++) {
                values[i] = new TestdataListValue("value" + (i + 1));
            }
            var entity = new TestdataListEntity("A", values);

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(() -> moveDirector.swapValuesInList(variableMetaModel, entity, 2, 4, 1, 3, false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("leftToIndex (4)")
                    .hasMessageContaining("rightFromIndex (1)");
        }

        @Test
        void swapValuesInListThrowsOnEmptySpan() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var values = new TestdataListValue[4];
            for (var i = 0; i < 4; i++) {
                values[i] = new TestdataListValue("value" + (i + 1));
            }
            var entity = new TestdataListEntity("A", values);

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(() -> moveDirector.swapValuesInList(variableMetaModel, entity, 1, 1, 2, 3, false))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void swapValuesBetweenListsDifferingLengths() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var valueA1 = new TestdataListValue("valueA1");
            var valueA2 = new TestdataListValue("valueA2");
            var valueA3 = new TestdataListValue("valueA3");
            var valueA4 = new TestdataListValue("valueA4");
            var entityA = new TestdataListEntity("A", valueA1, valueA2, valueA3, valueA4);
            var valueB1 = new TestdataListValue("valueB1");
            var valueB2 = new TestdataListValue("valueB2");
            var valueB3 = new TestdataListValue("valueB3");
            var entityB = new TestdataListEntity("B", valueB1, valueB2, valueB3);

            // Swap the span [1, 3) (valueA2, valueA3) on A with the span [0, 1) (valueB1) on B.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            moveDirector.swapValuesBetweenLists(variableMetaModel, entityA, 1, 3, entityB, 0, 1, false);
            assertThat(entityA.getValueList()).containsExactly(valueA1, valueB1, valueA4);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 2);
            assertThat(entityB.getValueList()).containsExactly(valueA2, valueA3, valueB2, valueB3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 0, 1);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 0, 2);

            // Undo it: the ranges close back to the ones from the very first notification for each entity.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(valueA1, valueA2, valueA3, valueA4);
            assertThat(entityB.getValueList()).containsExactly(valueB1, valueB2, valueB3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 0, 1);
        }

        @Test
        void swapValuesBetweenListsThrowsOnSameEntity() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entity = new TestdataListEntity("A", new TestdataListValue("value1"), new TestdataListValue("value2"),
                    new TestdataListValue("value3"), new TestdataListValue("value4"));

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(
                    () -> moveDirector.swapValuesBetweenLists(variableMetaModel, entity, 0, 1, entity, 2, 3, false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("must be different")
                    .hasMessageContaining("swapValuesInList");
        }

        @Test
        void swapValuesBetweenListsThrowsOnEmptySpan() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entityA = new TestdataListEntity("A", new TestdataListValue("value1"));
            var entityB = new TestdataListEntity("B", new TestdataListValue("value2"));

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(
                    () -> moveDirector.swapValuesBetweenLists(variableMetaModel, entityA, 0, 0, entityB, 0, 1, false))
                    .isInstanceOf(IllegalArgumentException.class);
        }

    }

    @Nested
    class ValueReplace {

        @Test
        void replaceValueInList() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var entity = new TestdataListEntity("A", value1, value2, value3);

            // Replace at replacementIndex=2 using sourceIndex=0 (sourceIndex < replacementIndex).
            // value3 is unassigned; value1 takes its position.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var replaced = moveDirector.replaceValue(variableMetaModel, entity, 0, 2);
            assertThat(replaced).isSameAs(value3);
            assertThat(entity.getValueList()).containsExactly(value2, value1);
            verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, value3);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
            verify(mockScoreDirector).beforeListVariableElementAssigned(variableDescriptor, value3);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableElementAssigned(variableDescriptor, value3);
            reset(mockScoreDirector);

            // Replace at replacementIndex=0 using sourceIndex=2 (sourceIndex > replacementIndex).
            // value1 is unassigned; value3 takes its position.
            moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            replaced = moveDirector.replaceValue(variableMetaModel, entity, 2, 0);
            assertThat(replaced).isSameAs(value1);
            assertThat(entity.getValueList()).containsExactly(value3, value2);
            verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, value1);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, value1);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3);
            verify(mockScoreDirector).beforeListVariableElementAssigned(variableDescriptor, value1);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 0, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 0, 3);
            verify(mockScoreDirector).afterListVariableElementAssigned(variableDescriptor, value1);
        }

        @Test
        void replaceValueInListThrowsOnSameIndex() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entity = new TestdataListEntity("A", new TestdataListValue("value1"), new TestdataListValue("value2"));
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(() -> moveDirector.replaceValue(variableMetaModel, entity, 1, 1))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void replaceValueInListThrowsOnNegativeIndex() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entity = new TestdataListEntity("A", new TestdataListValue("value1"), new TestdataListValue("value2"));
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(() -> moveDirector.replaceValue(variableMetaModel, entity, -1, 1))
                    .isInstanceOf(IndexOutOfBoundsException.class);
        }

        @Test
        void replaceValueBetweenLists() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var valueA1 = new TestdataListValue("valueA1");
            var valueA2 = new TestdataListValue("valueA2");
            var valueA3 = new TestdataListValue("valueA3");
            var entityA = new TestdataListEntity("A", valueA1, valueA2, valueA3);
            var valueB1 = new TestdataListValue("valueB1");
            var valueB2 = new TestdataListValue("valueB2");
            var valueB3 = new TestdataListValue("valueB3");
            var entityB = new TestdataListEntity("B", valueB1, valueB2, valueB3);

            // Replace valueA2 (sourceEntity index 1) with valueB3 (replacementEntity index 2).
            // valueA2 is unassigned; valueB3 moves into entityA; entityB shrinks by one.
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var replaced = moveDirector.replaceValue(variableMetaModel, entityB, 2, entityA, 1);
            assertThat(replaced).isSameAs(valueA2);
            assertThat(entityA.getValueList()).containsExactly(valueA1, valueB3, valueA3);
            assertThat(entityB.getValueList()).containsExactly(valueB1, valueB2);
            verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, valueA2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 2, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 2, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 2);
            verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, valueA2);

            // Undo it.
            reset(mockScoreDirector);
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(valueA1, valueA2, valueA3);
            assertThat(entityB.getValueList()).containsExactly(valueB1, valueB2, valueB3);
            verify(mockScoreDirector).beforeListVariableElementAssigned(variableDescriptor, valueA2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 2);
            verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 2, 2);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 2, 3);
            verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 2);
            verify(mockScoreDirector).afterListVariableElementAssigned(variableDescriptor, valueA2);
        }

    }

    @Nested
    class SubListUnassign {

        @Test
        void unassignValuesRemovesSpan() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var value1 = new TestdataListValue("value1");
            var value2 = new TestdataListValue("value2");
            var value3 = new TestdataListValue("value3");
            var value4 = new TestdataListValue("value4");
            var value5 = new TestdataListValue("value5");
            var entity = new TestdataListEntity("A", value1, value2, value3, value4, value5);

            // Unassign the span [1, 4) (value2, value3, value4).
            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();
            var unassignedValues = moveDirector.unassignValues(variableMetaModel, entity, 1, 4);
            assertThat(unassignedValues).containsExactly(value2, value3, value4);
            assertThat(entity.getValueList()).containsExactly(value1, value5);
            var inOrder = inOrder(mockScoreDirector);
            inOrder.verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, value2);
            inOrder.verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, value3);
            inOrder.verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, value4);
            inOrder.verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entity, 1, 4);
            inOrder.verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entity, 1, 1);
            inOrder.verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, value2);
            inOrder.verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, value3);
            inOrder.verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, value4);

            // Undo it.
            moveDirector.close();
            assertThat(entity.getValueList()).containsExactly(value1, value2, value3, value4, value5);
        }

        @Test
        void unassignValuesThrowsOnEmptySpan() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entity = new TestdataListEntity("A", new TestdataListValue("value1"), new TestdataListValue("value2"));

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var moveDirector = new MoveDirector<>(mockScoreDirector);
            assertThatThrownBy(() -> moveDirector.unassignValues(variableMetaModel, entity, 1, 1))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("toIndex (1)")
                    .hasMessageContaining("fromIndex (1)");
        }

    }

    @Nested
    class MassMove {

        @Test
        void massMoveValuesGathersFromMultipleEntitiesToOneDestinationInOneFlush() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var a1 = new TestdataListValue("a1");
            var a2 = new TestdataListValue("a2");
            var b1 = new TestdataListValue("b1");
            var b2 = new TestdataListValue("b2");
            var c1 = new TestdataListValue("c1");
            var entityA = new TestdataListEntity("A", a1, a2);
            var entityB = new TestdataListEntity("B", b1, b2);
            var entityC = new TestdataListEntity("C", c1);

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var stateMock = mock(ListVariableState.class);
            when(stateMock.getElementPosition(a2)).thenReturn(ElementPosition.of(entityA, 1));
            when(stateMock.getElementPosition(b1)).thenReturn(ElementPosition.of(entityB, 0));
            when(mockScoreDirector.getListVariableState(any(ListVariableDescriptor.class))).thenReturn(stateMock);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();

            // Gather a2 (from A) and b1 (from B) to the front of C - two source entities, one destination.
            var destination = ElementPosition.of(entityC, 0);
            var gathered = moveDirector.massMoveValues(variableMetaModel, List.of(a2, b1), destination);

            assertThat(gathered).containsExactly(a2, b1);
            assertThat(entityA.getValueList()).containsExactly(a1);
            assertThat(entityB.getValueList()).containsExactly(b2);
            assertThat(entityC.getValueList()).containsExactly(a2, b1, c1);

            var inOrder = inOrder(mockScoreDirector);
            inOrder.verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, a2);
            inOrder.verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 2);
            inOrder.verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 1);
            inOrder.verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, a2);
            inOrder.verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, b1);
            inOrder.verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityB, 0, 1);
            inOrder.verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityB, 0, 0);
            inOrder.verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, b1);
            inOrder.verify(mockScoreDirector).beforeListVariableElementAssigned(variableDescriptor, a2);
            inOrder.verify(mockScoreDirector).beforeListVariableElementAssigned(variableDescriptor, b1);
            inOrder.verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityC, 0, 0);
            inOrder.verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityC, 0, 2);
            inOrder.verify(mockScoreDirector).afterListVariableElementAssigned(variableDescriptor, a2);
            inOrder.verify(mockScoreDirector).afterListVariableElementAssigned(variableDescriptor, b1);
            // The whole point of this method: one flush, no matter how many entities or values were touched.
            verify(mockScoreDirector, times(1)).updateShadowVariables();

            // Undo restores every affected entity.
            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(a1, a2);
            assertThat(entityB.getValueList()).containsExactly(b1, b2);
            assertThat(entityC.getValueList()).containsExactly(c1);
        }

        @Test
        void massMoveValuesBatchesMultipleMembersOfTheSameEntityIntoOneBracket() {
            var solutionMetaModel = TestdataListSolution.buildSolutionDescriptor().getMetaModel();
            var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var variableDescriptor =
                    ((DefaultPlanningListVariableMetaModel<TestdataListSolution, TestdataListEntity, TestdataListValue>) variableMetaModel)
                            .variableDescriptor();

            var a1 = new TestdataListValue("a1");
            var a2 = new TestdataListValue("a2");
            var a3 = new TestdataListValue("a3");
            var a4 = new TestdataListValue("a4");
            var entityA = new TestdataListEntity("A", a1, a2, a3, a4);

            var mockScoreDirector = (InnerScoreDirector<TestdataListSolution, ?>) mock(InnerScoreDirector.class);
            var stateMock = mock(ListVariableState.class);
            when(stateMock.getElementPosition(a2)).thenReturn(ElementPosition.of(entityA, 1));
            when(stateMock.getElementPosition(a4)).thenReturn(ElementPosition.of(entityA, 3));
            when(mockScoreDirector.getListVariableState(any(ListVariableDescriptor.class))).thenReturn(stateMock);
            var moveDirector = new MoveDirector<>(mockScoreDirector).ephemeral();

            // a2 and a4 both come from A - this must collapse into ONE bracket for A, not two, with a3 surviving
            // in between them.
            var gathered = moveDirector.massMoveValues(variableMetaModel, List.of(a2, a4), null);

            assertThat(gathered).containsExactly(a2, a4);
            assertThat(entityA.getValueList()).containsExactly(a1, a3);

            var inOrder = inOrder(mockScoreDirector);
            inOrder.verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, a2);
            inOrder.verify(mockScoreDirector).beforeListVariableElementUnassigned(variableDescriptor, a4);
            inOrder.verify(mockScoreDirector).beforeListVariableChanged(variableDescriptor, entityA, 1, 4);
            inOrder.verify(mockScoreDirector).afterListVariableChanged(variableDescriptor, entityA, 1, 2);
            inOrder.verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, a2);
            inOrder.verify(mockScoreDirector).afterListVariableElementUnassigned(variableDescriptor, a4);
            verify(mockScoreDirector, times(1)).updateShadowVariables();

            moveDirector.close();
            assertThat(entityA.getValueList()).containsExactly(a1, a2, a3, a4);
        }

    }

    // ************************************************************************
    // Value ranges and pinning
    // ************************************************************************

    @Test
    void getValueRangeIncludesNullForUnassignedAllowingVariable() {
        var solutionDescriptor = TestdataAllowsUnassignedSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataAllowsUnassignedEntity.class).basicVariable();
        var scoreDirectorFactory = new EasyScoreDirectorFactory<>(solutionDescriptor,
                new TestdataAllowsUnassignedEasyScoreCalculator(), EnvironmentMode.PHASE_ASSERT);
        var scoreDirector = scoreDirectorFactory.buildScoreDirector();
        var solution = TestdataAllowsUnassignedSolution.generateSolution();
        scoreDirector.setWorkingSolution(solution);

        var moveDirector = new MoveDirector<>(scoreDirector);
        var entity = solution.getEntityList().getFirst();

        // getValueRange must return the cached range with its NullAllowingValueRange wrapper intact (not unwrapped), or isValueInRange - now a default delegating to getValueRange(...).contains(...) - would silently start rejecting null for every variable that allows unassigned.
        var range = moveDirector.getValueRange(variableMetaModel, entity);
        assertThat(range.contains(null)).isTrue();
        assertThat(moveDirector.isValueInRange(variableMetaModel, entity, null)).isTrue();
    }

    @Test
    void twoArgIsValueInRangeThrowsForEntityScopedRange() {
        var solutionMetaModel = TestdataEntityProvidingSolution.buildMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntityProvidingEntity.class).basicVariable();

        var mockScoreDirector = mock(InnerScoreDirector.class);
        var moveDirector = new MoveDirector<TestdataEntityProvidingSolution, SimpleScore>(mockScoreDirector);

        // The 2-arg overload only works for a solution-scoped range; this variable's range is on the entity, so it must fail loudly instead of silently checking against a null entity.
        assertThatThrownBy(() -> moveDirector.isValueInRange(variableMetaModel, new TestdataValue("value")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("has a value range on an entity, not on the solution");
    }

    @Test
    void getEntitiesWithValueInRangeExcludesPinnedEntitiesForEntityRange() {
        var solutionDescriptor = TestdataPinnedEntityProvidingSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataPinnedEntityProvidingEntity.class)
                .basicVariable("value", TestdataValue.class);
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var v3 = new TestdataValue("v3");
        var pinned = new TestdataPinnedEntityProvidingEntity("pinned", List.of(v1, v2), v1, true);
        var e2 = new TestdataPinnedEntityProvidingEntity("e2", List.of(v1, v2), v2, false);
        var e3 = new TestdataPinnedEntityProvidingEntity("e3", List.of(v2, v3), v3, false);
        var solution = new TestdataPinnedEntityProvidingSolution("s", List.of(pinned, e2, e3));
        var scoreDirector =
                new EasyScoreDirectorFactory<>(solutionDescriptor, s -> SimpleScore.ZERO, EnvironmentMode.PHASE_ASSERT)
                        .buildScoreDirector();
        scoreDirector.setWorkingSolution(solution);
        var moveDirector = new MoveDirector<>(scoreDirector);

        assertSoftly(softly -> {
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v1)).containsExactly(e2);
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v2)).containsExactlyInAnyOrder(e2,
                    e3);
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v3)).containsExactly(e3);
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, new TestdataValue("unknown")))
                    .isEmpty();
        });
        var list = moveDirector.getEntitiesWithValueInRange(variableMetaModel, v2);
        assertThatThrownBy(() -> list.add(e2)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> list.sort(null)).isInstanceOf(UnsupportedOperationException.class);

        // A problem change resets the working solution, which rebuilds the movable lists.
        pinned.setPinned(false);
        scoreDirector.setWorkingSolution(solution);
        assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v1)).containsExactlyInAnyOrder(pinned, e2);
    }

    @Test
    void getEntitiesWithValueInRangeExcludesPinnedEntitiesForSolutionRange() {
        var solutionDescriptor = TestdataPinnedSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataPinnedEntity.class)
                .basicVariable("value", TestdataValue.class);
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var pinned = new TestdataPinnedEntity("pinned", v1, true);
        var e2 = new TestdataPinnedEntity("e2", v2, false);
        var e3 = new TestdataPinnedEntity("e3", v1, false);
        var solution = new TestdataPinnedSolution("s");
        solution.setValueList(List.of(v1, v2));
        solution.setEntityList(List.of(pinned, e2, e3));
        var scoreDirector = new EasyScoreDirectorFactory<>(solutionDescriptor,
                s -> SimpleScore.ZERO,
                EnvironmentMode.PHASE_ASSERT)
                .buildScoreDirector();
        scoreDirector.setWorkingSolution(solution);
        var moveDirector = new MoveDirector<>(scoreDirector);

        assertSoftly(softly -> {
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v1)).containsExactly(e2, e3);
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v2)).containsExactly(e2, e3);
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, new TestdataValue("unknown")))
                    .isEmpty();
        });
        var list = moveDirector.getEntitiesWithValueInRange(variableMetaModel, v1);
        assertThatThrownBy(() -> list.add(e2)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void getEntitiesWithValueInRangeExcludesEntitiesPinnedBySubclass() {
        var solutionDescriptor = TestdataExtendedPinnedSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataPinnedEntity.class)
                .basicVariable("value", TestdataValue.class);
        var v1 = new TestdataValue("v1");
        var movable = new TestdataPinnedEntity("movable", v1, false);
        var pinnedByParent = new TestdataExtendedPinnedEntity("pinnedByParent", v1, true, v1, false);
        var pinnedBySubclass = new TestdataExtendedPinnedEntity("pinnedBySubclass", v1, false, v1, true);
        var movableSubclass = new TestdataExtendedPinnedEntity("movableSubclass", v1, false, v1, false);
        var solution = new TestdataExtendedPinnedSolution("s");
        solution.setValueList(List.of(v1));
        solution.setSubValueList(List.of(v1));
        solution.setEntityList(List.of(movable, pinnedByParent, pinnedBySubclass, movableSubclass));
        var scoreDirector = new EasyScoreDirectorFactory<>(solutionDescriptor,
                s -> SimpleScore.ZERO,
                EnvironmentMode.PHASE_ASSERT)
                .buildScoreDirector();
        scoreDirector.setWorkingSolution(solution);
        var moveDirector = new MoveDirector<>(scoreDirector);

        assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v1))
                .containsExactlyInAnyOrder(movable, movableSubclass);
    }

    @Test
    void isPinnedOfInheritedVariableSeesPinDeclaredOnSubclass() {
        var solutionDescriptor = TestdataExtendedPinnedSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataPinnedEntity.class)
                .basicVariable("value", TestdataValue.class);
        var v1 = new TestdataValue("v1");
        var movable = new TestdataPinnedEntity("movable", v1, false);
        var pinnedByParent = new TestdataExtendedPinnedEntity("pinnedByParent", v1, true, v1, false);
        var pinnedBySubclass = new TestdataExtendedPinnedEntity("pinnedBySubclass", v1, false, v1, true);
        var movableSubclass = new TestdataExtendedPinnedEntity("movableSubclass", v1, false, v1, false);
        var solution = new TestdataExtendedPinnedSolution("s");
        solution.setValueList(List.of(v1));
        solution.setSubValueList(List.of(v1));
        solution.setEntityList(List.of(movable, pinnedByParent, pinnedBySubclass, movableSubclass));
        var scoreDirector = new EasyScoreDirectorFactory<>(solutionDescriptor,
                s -> SimpleScore.ZERO,
                EnvironmentMode.PHASE_ASSERT)
                .buildScoreDirector();
        scoreDirector.setWorkingSolution(solution);
        var moveDirector = new MoveDirector<>(scoreDirector);

        assertSoftly(softly -> {
            softly.assertThat(moveDirector.isPinned(variableMetaModel, movable)).isFalse();
            softly.assertThat(moveDirector.isPinned(variableMetaModel, pinnedByParent)).isTrue();
            softly.assertThat(moveDirector.isPinned(variableMetaModel, pinnedBySubclass)).isTrue();
            softly.assertThat(moveDirector.isPinned(variableMetaModel, movableSubclass)).isFalse();
        });
    }

    @Test
    void getEntitiesWithValueInRangeOfInheritedVariableReturnsOnlySubclassForSolutionRange() {
        var solutionDescriptor = TestdataExtendedPinnedSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataExtendedPinnedEntity.class)
                .basicVariable("value", TestdataValue.class);
        var v1 = new TestdataValue("v1");
        var movable = new TestdataPinnedEntity("movable", v1, false);
        var movableSubclass = new TestdataExtendedPinnedEntity("movableSubclass", v1, false, v1, false);
        var solution = new TestdataExtendedPinnedSolution("s");
        solution.setValueList(List.of(v1));
        solution.setSubValueList(List.of(v1));
        solution.setEntityList(List.of(movable, movableSubclass));
        var scoreDirector = new EasyScoreDirectorFactory<>(solutionDescriptor,
                s -> SimpleScore.ZERO,
                EnvironmentMode.PHASE_ASSERT)
                .buildScoreDirector();
        scoreDirector.setWorkingSolution(solution);
        var moveDirector = new MoveDirector<>(scoreDirector);

        assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v1))
                .containsExactly(movableSubclass);
    }

    @Test
    void getEntitiesWithValueInRangeOfInheritedVariableReturnsOnlySubclassForEntityRange() {
        var solutionDescriptor = SolutionDescriptor.buildSolutionDescriptor(TestdataEntityRangeSolution.class,
                TestdataEntityRangeBaseEntity.class, TestdataEntityRangeChildEntity.class);
        var baseMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataEntityRangeBaseEntity.class)
                .basicVariable("value", String.class);
        var childMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataEntityRangeChildEntity.class)
                .basicVariable("value", String.class);
        var base = new TestdataEntityRangeBaseEntity(0, List.of("a", "b"));
        var child = new TestdataEntityRangeChildEntity(1, List.of("a", "b"));
        var solution = new TestdataEntityRangeSolution();
        solution.setEntityList(List.of(base, child));
        var scoreDirector = new EasyScoreDirectorFactory<>(solutionDescriptor,
                s -> SimpleScore.ZERO,
                EnvironmentMode.PHASE_ASSERT)
                .buildScoreDirector();
        scoreDirector.setWorkingSolution(solution);
        var moveDirector = new MoveDirector<>(scoreDirector);

        assertSoftly(softly -> {
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(childMetaModel, "a")).containsExactly(child);
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(baseMetaModel, "a"))
                    .containsExactlyInAnyOrder(base, child);
            // The filtered list is cached.
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(childMetaModel, "a"))
                    .isSameAs(moveDirector.getEntitiesWithValueInRange(childMetaModel, "a"));
        });
        var list = moveDirector.getEntitiesWithValueInRange(childMetaModel, "a");
        assertThatThrownBy(() -> list.add(child)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void getEntitiesWithValueInRangeKeepsListEntitiesPinnedOnlyUpToAnIndex() {
        var solutionDescriptor = TestdataListPinnedEntityProvidingSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataListPinnedEntityProvidingEntity.class)
                .<TestdataValue> listVariable();
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var pinned = new TestdataListPinnedEntityProvidingEntity("pinned", List.of(v1, v2));
        pinned.setPinned(true);
        var partiallyPinned = new TestdataListPinnedEntityProvidingEntity("partiallyPinned", List.of(v1, v2));
        partiallyPinned.setValueList(new ArrayList<>(List.of(v1)));
        partiallyPinned.setPinIndex(1);
        var free = new TestdataListPinnedEntityProvidingEntity("free", List.of(v2));
        free.setValueList(new ArrayList<>(List.of(v2)));
        var solution = new TestdataListPinnedEntityProvidingSolution();
        solution.setEntityList(List.of(pinned, partiallyPinned, free));
        var scoreDirector = new EasyScoreDirectorFactory<>(solutionDescriptor,
                s -> SimpleScore.ZERO,
                EnvironmentMode.PHASE_ASSERT)
                .buildScoreDirector();
        scoreDirector.setWorkingSolution(solution);
        var moveDirector = new MoveDirector<>(scoreDirector);

        assertSoftly(softly -> {
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v1))
                    .containsExactly(partiallyPinned);
            softly.assertThat(moveDirector.getEntitiesWithValueInRange(variableMetaModel, v2))
                    .containsExactlyInAnyOrder(partiallyPinned, free);
        });
    }

    @Test
    void getValuesSharingRangeWithExcludesPinnedValuesForSolutionRange() {
        var solutionDescriptor = TestdataPinnedWithIndexListSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataPinnedWithIndexListEntity.class)
                .<TestdataPinnedWithIndexListValue> listVariable();
        var solution = TestdataPinnedWithIndexListSolution.generateInitializedSolution(6, 3);
        var pinned = solution.getEntityList().get(0);
        pinned.setPinned(true);
        var partiallyPinned = solution.getEntityList().get(1);
        partiallyPinned.setPinIndex(1);
        var scoreDirector = new EasyScoreDirectorFactory<>(solutionDescriptor,
                s -> SimpleScore.ZERO,
                EnvironmentMode.PHASE_ASSERT)
                .buildScoreDirector();
        scoreDirector.setWorkingSolution(solution);
        var moveDirector = new MoveDirector<>(scoreDirector);
        var expected = new ArrayList<>(solution.getValueList());
        expected.removeAll(pinned.getValueList());
        expected.remove(partiallyPinned.getValueList().getFirst());

        var list = moveDirector.getValuesSharingRangeWith(variableMetaModel, solution.getValueList().getFirst());
        assertSoftly(softly -> {
            softly.assertThat(list).containsExactlyElementsOf(expected);
            softly.assertThat(moveDirector.getValuesSharingRangeWith(variableMetaModel,
                    new TestdataPinnedWithIndexListValue("unknown"))).isEmpty();
        });
        var first = list.getFirst();
        assertThatThrownBy(() -> list.add(first)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void getValuesSharingRangeWithForEntityRange() {
        var solutionDescriptor = TestdataListPinnedEntityProvidingSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataListPinnedEntityProvidingEntity.class)
                .<TestdataValue> listVariable();
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var v3 = new TestdataValue("v3");
        var v4 = new TestdataValue("v4");
        var e1 = new TestdataListPinnedEntityProvidingEntity("e1", List.of(v1, v2));
        e1.setValueList(new ArrayList<>(List.of(v1)));
        e1.setPinned(true);
        var e2 = new TestdataListPinnedEntityProvidingEntity("e2", List.of(v2, v3));
        var v7 = new TestdataValue("v7");
        var e3 = new TestdataListPinnedEntityProvidingEntity("e3", List.of(v4, v7));
        var v5 = new TestdataValue("v5");
        var v6 = new TestdataValue("v6");
        var e4 = new TestdataListPinnedEntityProvidingEntity("e4", List.of(v2, v5, v6));
        e4.setValueList(new ArrayList<>(List.of(v5, v6)));
        e4.setPinIndex(1);
        var solution = new TestdataListPinnedEntityProvidingSolution();
        solution.setEntityList(List.of(e1, e2, e3, e4));
        var scoreDirector = new EasyScoreDirectorFactory<>(solutionDescriptor,
                s -> SimpleScore.ZERO,
                EnvironmentMode.PHASE_ASSERT)
                .buildScoreDirector();
        scoreDirector.setWorkingSolution(solution);
        var moveDirector = new MoveDirector<>(scoreDirector);

        // Pinned values never appear: v1 is in the pinned e1, v5 is before the pin index of e4.
        assertSoftly(softly -> {
            softly.assertThat(moveDirector.getValuesSharingRangeWith(variableMetaModel, v1)).containsExactly(v2);
            softly.assertThat(moveDirector.getValuesSharingRangeWith(variableMetaModel, v2)).isSubsetOf(v2, v3, v6)
                    .contains(v3, v6);
            softly.assertThat(moveDirector.getValuesSharingRangeWith(variableMetaModel, v4)).isSubsetOf(v4, v7)
                    .contains(v7);
            softly.assertThat(moveDirector.getValuesSharingRangeWith(variableMetaModel, new TestdataValue("unknown")))
                    .isEmpty();
        });
        var list = moveDirector.getValuesSharingRangeWith(variableMetaModel, v2);
        assertThatThrownBy(() -> list.add(v4)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> list.sort(null)).isInstanceOf(UnsupportedOperationException.class);
    }

    // ************************************************************************
    // Undoing ephemeral moves
    // ************************************************************************

    @Test
    void undoNestedPhaseMove() {
        var innerScoreDirector = (InnerScoreDirector<TestdataListSolution, SimpleScore>) mock(InnerScoreDirector.class);
        var moveDirector = new MoveDirector<>(innerScoreDirector);
        var listVariableState = mock(ListVariableState.class);
        var listVariableDescriptor = mock(ListVariableDescriptor.class);
        var supplyManager = mock(SupplyManager.class);
        var ruinRecreateConstructionHeuristicPhaseBuilder = mock(RuinRecreateConstructionHeuristicPhaseBuilder.class);
        var constructionHeuristicPhase = mock(RuinRecreateConstructionHeuristicPhase.class);

        // The objective is to simulate the reassignment of v1 from e1 to e2
        // The R&R move analyzes only e1 initially,
        // since it is impossible to know that v1 will be assigned to e2 during the nested CH phase
        var v1 = new TestdataListValue("v1");
        var v2 = new TestdataListValue("v2");
        var e1 = new TestdataListEntity("e1", v1);
        var e2 = new TestdataListEntity("e2", v2, v1);
        var s1 = new TestdataListSolution();
        s1.setEntityList(List.of(e1, e2));
        s1.setValueList(List.of(v1, v2));
        when(innerScoreDirector.getWorkingSolution()).thenReturn(s1);
        when(innerScoreDirector.isDerived()).thenReturn(false);
        when(innerScoreDirector.getSupplyManager()).thenReturn(supplyManager);
        when(innerScoreDirector.getListVariableState(any(ListVariableDescriptor.class))).thenReturn(listVariableState);
        // 1 - v1 is on e1 list
        // 2 - v1 moves to e2 list
        when(listVariableState.getElementPosition(any())).thenReturn(ElementPosition.of(e1, 0),
                ElementPosition.of(e2, 1));
        when(listVariableState.getSourceVariableDescriptor()).thenReturn(listVariableDescriptor);
        when(listVariableDescriptor.getFirstUnpinnedIndex(any())).thenReturn(0);
        // Answer per entity, not per invocation order, and keep getListSize consistent with getValue -
        // the real ListVariableDescriptor.getListSize(entity) IS getValue(entity).size(), and the
        // recorder verifies that the reported range accounts for the list's actual length change.
        when(listVariableDescriptor.getValue(any()))
                .thenAnswer(invocation -> invocation.<TestdataListEntity> getArgument(0).getValueList());
        when(listVariableDescriptor.getListSize(any()))
                .thenAnswer(invocation -> invocation.<TestdataListEntity> getArgument(0).getValueList().size());
        // Ignore the nested phase but simulates v1 moving to e2
        when(ruinRecreateConstructionHeuristicPhaseBuilder.withElementsToRecreate(any()))
                .thenReturn(ruinRecreateConstructionHeuristicPhaseBuilder);
        when(ruinRecreateConstructionHeuristicPhaseBuilder.withElementsToRuin(any()))
                .thenReturn(ruinRecreateConstructionHeuristicPhaseBuilder);
        when(ruinRecreateConstructionHeuristicPhaseBuilder.ensureThreadSafe(any()))
                .thenReturn(ruinRecreateConstructionHeuristicPhaseBuilder);
        when(ruinRecreateConstructionHeuristicPhaseBuilder.build()).thenReturn(constructionHeuristicPhase);
        when(constructionHeuristicPhase.getMissingUpdatedElementsMap()).thenReturn(Map.of(e2, List.of(v2)));

        var ephemeralMoveDirector = moveDirector.ephemeral();
        var move = new SelectorBasedListRuinRecreateMove<TestdataListSolution>(listVariableDescriptor,
                ruinRecreateConstructionHeuristicPhaseBuilder, new SolverScope<>(), List.of(v1),
                new LinkedHashSet<>(Set.of(e1)), 0L);
        move.execute(ephemeralMoveDirector);
        var undoMove = (RecordedUndoMove<TestdataListSolution>) ephemeralMoveDirector.createUndoMove();
        // e1 must be analyzed at the beginning of the move execution
        assertThat(undoMove.variableChangeActionList().stream().anyMatch(action -> {
            if (action instanceof ListVariableBeforeChangeAction<?, ?, ?> beforeChangeAction) {
                return beforeChangeAction.entity() == e1 && beforeChangeAction.fromIndex() == 0
                        && beforeChangeAction.originalToIndex() == 1 && beforeChangeAction.oldValue().size() == 1
                        && beforeChangeAction.oldValue().getFirst().equals(v1);
            }
            return false;
        })).isTrue();
        // e2 is not analyzed at the beginning of move execution,
        // but it must have a before list change event to restore the original elements.
        assertThat(undoMove.variableChangeActionList().stream().anyMatch(action -> {
            if (action instanceof ListVariableBeforeChangeAction<?, ?, ?> beforeChangeAction) {
                return beforeChangeAction.entity() == e2 && beforeChangeAction.fromIndex() == 0
                        && beforeChangeAction.originalToIndex() == 1 && beforeChangeAction.oldValue().size() == 1
                        && beforeChangeAction.oldValue().getFirst().equals(v2);
            }
            return false;
        })).isTrue();
        ephemeralMoveDirector.close();
    }

    @Test
    void testSolverScopeNestedPhase() {
        var innerScoreDirector = (InnerScoreDirector<TestdataSolution, SimpleScore>) mock(InnerScoreDirector.class);
        var moveDirector = new MoveDirector<>(innerScoreDirector);
        var genuineVariableDescriptor = mock(GenuineVariableDescriptor.class);
        var supplyManager = mock(SupplyManager.class);
        var ruinRecreateConstructionHeuristicPhaseBuilder = mock(RuinRecreateConstructionHeuristicPhaseBuilder.class);
        var constructionHeuristicPhase = mock(RuinRecreateConstructionHeuristicPhase.class);
        var mainSolverScope = new SolverScope<TestdataSolution>();

        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var e1 = new TestdataEntity("e1", v1);
        var e2 = new TestdataEntity("e2", v2);
        var s1 = new TestdataSolution();
        s1.setEntityList(List.of(e1, e2));
        s1.setValueList(List.of(v1, v2));
        when(innerScoreDirector.getWorkingSolution()).thenReturn(s1);
        when(innerScoreDirector.isDerived()).thenReturn(false);
        when(innerScoreDirector.getSupplyManager()).thenReturn(supplyManager);
        when(ruinRecreateConstructionHeuristicPhaseBuilder.withElementsToRecreate(any()))
                .thenReturn(ruinRecreateConstructionHeuristicPhaseBuilder);
        when(ruinRecreateConstructionHeuristicPhaseBuilder.ensureThreadSafe(any()))
                .thenReturn(ruinRecreateConstructionHeuristicPhaseBuilder);
        when(ruinRecreateConstructionHeuristicPhaseBuilder.build()).thenReturn(constructionHeuristicPhase);
        var ephemeralMoveDirector = moveDirector.ephemeral();
        var move = new SelectorBasedRuinRecreateMove<TestdataSolution>(genuineVariableDescriptor,
                ruinRecreateConstructionHeuristicPhaseBuilder, mainSolverScope, List.of(v1), new LinkedHashSet<>(Set.of(e1)),
                0L);
        move.execute(ephemeralMoveDirector);
        // Not using the main solver scope
        verify(constructionHeuristicPhase, times(0)).solve(mainSolverScope);
        // Uses a new instance of SolverScope
        verify(constructionHeuristicPhase, times(1)).solve(any());
        ephemeralMoveDirector.close();
    }

    @Test
    void undoCascadingUpdateShadowVariable() {
        var solutionDescriptor = TestdataSingleCascadingSolution.buildSolutionDescriptor();
        var scoreCalculator = new TestdataSingleCascadingEasyScoreCalculator();
        var scoreDirectorFactory =
                new EasyScoreDirectorFactory<>(solutionDescriptor, scoreCalculator, EnvironmentMode.PHASE_ASSERT);
        var innerScoreDirector = scoreDirectorFactory.buildScoreDirector();
        var moveDirector = new MoveDirector<>(innerScoreDirector);

        var entityA = new TestdataSingleCascadingEntity("Entity A");
        var valueA = new TestdataSingleCascadingValue(0);
        var valueB = new TestdataSingleCascadingValue(1);
        var workingSolution = new TestdataSingleCascadingSolution();
        workingSolution.setEntityList(List.of(entityA));
        workingSolution.setValueList(List.of(valueA, valueB));

        innerScoreDirector.setWorkingSolution(workingSolution);
        assertThat(workingSolution.getValueList()).map(TestdataSingleCascadingValue::getCascadeValue).allMatch(Objects::isNull);

        var ephemeralMoveDirector = moveDirector.ephemeral();
        var move = new SelectorBasedListAssignMove<>(TestdataSingleCascadingEntity.buildVariableDescriptorForValueList(),
                valueA, entityA, 0);
        move.execute(ephemeralMoveDirector);
        assertThat(valueA.getCascadeValue()).isNotNull();
        ephemeralMoveDirector.close();

        // After the move is undone, the cascade value must be reset
        assertThat(valueA.getCascadeValue()).isNull();
    }

    @Test
    void twoUnassignsInARow() {
        var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataListEntity.class)
                .listVariable("valueList", TestdataListValue.class);

        var expectedValueA1 = new TestdataListValue("valueA1");
        var expectedValueA2 = new TestdataListValue("valueA2");
        var expectedValueA3 = new TestdataListValue("valueA3");
        var entityA = new TestdataListEntity("A", expectedValueA1, expectedValueA2, expectedValueA3);
        var solution = new TestdataListSolution();
        solution.setEntityList(List.of(entityA));
        solution.setValueList(List.of(expectedValueA1, expectedValueA2, expectedValueA3));
        SolutionManager.updateShadowVariables(solution);

        var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataListEntity.class)
                        .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                EnvironmentMode.FULL_ASSERT);
        var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
        scoreDirector.setWorkingSolution(solution);
        scoreDirector.calculateScore();

        var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
        moveDirector.unassignValue(variableMetaModel, expectedValueA2);
        moveDirector.unassignValue(variableMetaModel, expectedValueA3);
        assertThat(entityA.getValueList()).containsExactly(expectedValueA1);

        // Undo it.
        moveDirector.close();
        assertThat(entityA.getValueList()).containsExactly(expectedValueA1, expectedValueA2, expectedValueA3);
    }

    @Test
    void twoChangesInARow() {
        var solutionDescriptor = TestdataMixedSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var firstVariableMetaModel = solutionMetaModel.genuineEntity(TestdataMixedEntity.class)
                .basicVariable("basicValue", TestdataMixedOtherValue.class);
        var secondVariableMetaModel = solutionMetaModel.genuineEntity(TestdataMixedEntity.class)
                .basicVariable("secondBasicValue", TestdataMixedOtherValue.class);

        var expectedValueA1 = new TestdataMixedOtherValue("valueA1", 0);
        var expectedValueA2 = new TestdataMixedOtherValue("valueA2", 0);

        var entityA = new TestdataMixedEntity("entityA", 0);
        var solution = new TestdataMixedSolution();
        solution.setEntityList(List.of(entityA));
        solution.setValueList(List.of());
        solution.setOtherValueList(List.of(expectedValueA1, expectedValueA2));

        var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                constraintFactory -> new Constraint[] { constraintFactory.forEach(TestdataMixedEntity.class)
                        .penalize(SimpleScore.ONE).asConstraint("Dummy constraint") },
                EnvironmentMode.FULL_ASSERT);
        var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
        scoreDirector.setWorkingSolution(solution);
        scoreDirector.calculateScore();

        var moveDirector = new MoveDirector<>(scoreDirector).ephemeral();
        moveDirector.changeVariable(firstVariableMetaModel, entityA, expectedValueA1);
        moveDirector.changeVariable(secondVariableMetaModel, entityA, expectedValueA2);
        assertThat(entityA.getBasicValue()).isSameAs(expectedValueA1);
        assertThat(entityA.getSecondBasicValue()).isSameAs(expectedValueA2);
        // "entityList" is the inverse relation of "basicValue" only, not "secondBasicValue".
        assertThat(expectedValueA1.getEntityList()).containsExactly(entityA);
        assertThat(expectedValueA2.getEntityList()).isEmpty();

        // Undo it.
        moveDirector.close();
        assertThat(entityA.getBasicValue()).isNull();
        assertThat(entityA.getSecondBasicValue()).isNull();
        assertThat(expectedValueA1.getEntityList()).isEmpty();
        assertThat(expectedValueA2.getEntityList()).isEmpty();
    }

    // ************************************************************************
    // Executing moves
    // ************************************************************************

    @Test
    void executeRejectsStructurallyFlawedMove() {
        var solutionDescriptor = TestdataDependencyNoInconsistentFieldSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataDependencyNoInconsistentFieldEntity.class)
                .listVariable("values", TestdataDependencyNoInconsistentFieldValue.class);

        var e1 = new TestdataDependencyNoInconsistentFieldEntity("a");
        var b1 = new TestdataDependencyNoInconsistentFieldValue("b1");
        var b2 = new TestdataDependencyNoInconsistentFieldValue("b2");
        b2.setDependencies(List.of(b1));
        e1.setValues(new ArrayList<>(List.of(b1, b2)));
        var solution = new TestdataDependencyNoInconsistentFieldSolution(List.of(e1), List.of(b1, b2));

        var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                new TestdataDependencyNoInconsistentFieldConstraintProvider(), EnvironmentMode.FULL_ASSERT);
        var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
        scoreDirector.setWorkingSolution(solution);
        scoreDirector.calculateScore();

        // Swapping the two values makes b2 (which depends on b1) precede b1, creating a dependency cycle.
        var move = Moves.swap(variableMetaModel, e1, 0, e1, 1);
        var moveDirector = new MoveDirector<>(scoreDirector);
        assertThatThrownBy(() -> moveDirector.execute(move))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContainingAll("caused the solution to become structurally flawed.",
                        "Maybe check that the move does not make shadow variables depend on each other in a cycle.");
    }

    @Test
    void restoreWorkingScoreWithIdentityPostprocessor() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);
        var previousScore = solutionDescriptor.<SimpleScore> getScore(solution);

        Move<TestdataSolution> move = solutionView -> solutionView.changeVariable(variableMetaModel, entity, badValue);
        var moveDirector = new MoveDirector<>(scoreDirector);
        var temporaryScore = Objects.requireNonNull(moveDirector.executeTemporary(move, score -> score));

        assertSoftly(softly -> {
            softly.assertThat(temporaryScore.raw()).isEqualTo(SimpleScore.of(-1));
            // The move was undone.
            softly.assertThat(entity.getValue()).isEqualTo(goodValue);
            // The working solution's score was restored to what it was before the temporary move.
            softly.assertThat(solutionDescriptor.<SimpleScore> getScore(solution)).isEqualTo(previousScore);
        });
    }

    @Test
    void restoreWorkingScoreWithPostprocessor() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);
        var previousScore = solutionDescriptor.<SimpleScore> getScore(solution);

        Move<TestdataSolution> move = solutionView -> solutionView.changeVariable(variableMetaModel, entity, badValue);
        var moveDirector = new MoveDirector<>(scoreDirector);
        var result = moveDirector.executeTemporary(move, score -> {
            // Called while the move is still applied, before it gets undone.
            assertThat(entity.getValue()).isEqualTo(badValue);
            assertThat(score.raw()).isEqualTo(SimpleScore.of(-1));
            return "postprocessed";
        });

        assertSoftly(softly -> {
            softly.assertThat(result).isEqualTo("postprocessed");
            softly.assertThat(entity.getValue()).isEqualTo(goodValue);
            softly.assertThat(solutionDescriptor.<SimpleScore> getScore(solution)).isEqualTo(previousScore);
        });
    }

    @Test
    void restoreWorkingScoreWithPostprocessorWithoutFreshScore() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);
        var previousScore = solutionDescriptor.<SimpleScore> getScore(solution);

        Move<TestdataSolution> move = solutionView -> solutionView.changeVariable(variableMetaModel, entity, badValue);
        var moveDirector = new MoveDirector<>(scoreDirector);
        var result = moveDirector.executeTemporary(move,
                sol -> sol.getEntityList().getFirst().getValue().getCode(), false);

        assertSoftly(softly -> {
            // Postprocessor ran while the move was still applied.
            softly.assertThat(result).isEqualTo("bad");
            // The move was undone.
            softly.assertThat(entity.getValue()).isEqualTo(goodValue);
            // guaranteeFreshScore is false, so the previous score is restored instead of being recalculated.
            softly.assertThat(solutionDescriptor.<SimpleScore> getScore(solution)).isEqualTo(previousScore);
        });
    }

    @Test
    void restoreWorkingScoreWithPostprocessorAndFreshScore() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);
        var previousScore = solutionDescriptor.<SimpleScore> getScore(solution);

        Move<TestdataSolution> move = solutionView -> solutionView.changeVariable(variableMetaModel, entity, badValue);
        var moveDirector = new MoveDirector<>(scoreDirector);
        var result = moveDirector.executeTemporary(move,
                sol -> sol.getEntityList().getFirst().getValue().getCode(), true);

        assertSoftly(softly -> {
            softly.assertThat(result).isEqualTo("bad");
            softly.assertThat(entity.getValue()).isEqualTo(goodValue);
            // guaranteeFreshScore is true, so the score is recalculated on the undone (reverted) solution,
            // which must equal the score from before the temporary move.
            softly.assertThat(solutionDescriptor.<SimpleScore> getScore(solution)).isEqualTo(previousScore);
        });
    }

    @Test
    void restoreWorkingScoreWhenHandlingStructurallyFlawedSolutions() {
        var solutionDescriptor = TestdataDependencyNoInconsistentFieldSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataDependencyNoInconsistentFieldEntity.class)
                .listVariable("values", TestdataDependencyNoInconsistentFieldValue.class);

        var e1 = new TestdataDependencyNoInconsistentFieldEntity("a");
        var b1 = new TestdataDependencyNoInconsistentFieldValue("b1");
        var b2 = new TestdataDependencyNoInconsistentFieldValue("b2");
        b2.setDependencies(List.of(b1));
        // b1 before b2 satisfies the dependency; this solution is not structurally flawed.
        e1.setValues(new ArrayList<>(List.of(b1, b2)));
        var solution = new TestdataDependencyNoInconsistentFieldSolution(List.of(e1), List.of(b1, b2));

        var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                new TestdataDependencyNoInconsistentFieldConstraintProvider(), EnvironmentMode.FULL_ASSERT);
        var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
        scoreDirector.setWorkingSolution(solution);
        scoreDirector.calculateScore();
        var previousScore = solutionDescriptor.<HardSoftScore> getScore(solution);

        // Swapping the two values makes b2 (which depends on b1) precede b1, creating a dependency cycle.
        var move = Moves.swap(variableMetaModel, e1, 0, e1, 1);
        var moveDirector = new MoveDirector<>(scoreDirector);
        var result = moveDirector.executeTemporaryHandlingStructurallyFlawedSolutions(move,
                sol -> "not flawed",
                sol -> "flawed",
                false);

        assertSoftly(softly -> {
            // The move made the solution structurally flawed, so the flawed-solution processor ran instead.
            softly.assertThat(result).isEqualTo("flawed");
            softly.assertThat(e1.getValues()).containsExactly(b1, b2);
            // guaranteeFreshScore is false, so the previous score must be restored,
            // exactly as executeTemporary(Move, Function, boolean) does.
            softly.assertThat(solutionDescriptor.<HardSoftScore> getScore(solution)).isEqualTo(previousScore);
        });
    }

    @Test
    void postprocessorFailureLeavesTheMoveApplied() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);
        var previousScore = solutionDescriptor.<SimpleScore> getScore(solution);

        Move<TestdataSolution> move = solutionView -> solutionView.changeVariable(variableMetaModel, entity, badValue);
        var moveDirector = new MoveDirector<>(scoreDirector);
        assertThatThrownBy(() -> moveDirector.executeTemporary(move, score -> {
            throw new IllegalStateException("Postprocessor failure.");
        })).isInstanceOf(IllegalStateException.class);

        assertSoftly(softly -> {
            // One rule for failure: if anything throws, the move is not undone,
            // because its recorded actions may be half-applied.
            softly.assertThat(entity.getValue()).isEqualTo(badValue);
            // The score was already calculated for the applied move, and is not restored either.
            softly.assertThat(solutionDescriptor.<SimpleScore> getScore(solution)).isEqualTo(SimpleScore.of(-1));
            softly.assertThat(solutionDescriptor.<SimpleScore> getScore(solution)).isNotEqualTo(previousScore);
        });
    }

    @Test
    void moveFailureLeavesTheMoveApplied() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);

        // The other half of the same rule: the move itself throws, after having changed something.
        Move<TestdataSolution> move = solutionView -> {
            solutionView.changeVariable(variableMetaModel, entity, badValue);
            throw new IllegalStateException("Move failure.");
        };
        var moveDirector = new MoveDirector<>(scoreDirector);
        assertThatThrownBy(() -> moveDirector.executeTemporary(move, score -> score))
                .isInstanceOf(IllegalStateException.class);

        assertThat(entity.getValue()).isEqualTo(badValue);
    }

    @Test
    void executeTemporaryProducingUndoMoveReturnsAnAlreadyAppliedUndoMove() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var solutionMetaModel = solutionDescriptor.getMetaModel();
        var variableMetaModel = solutionMetaModel.genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);

        Move<TestdataSolution> move = solutionView -> solutionView.changeVariable(variableMetaModel, entity, badValue);
        var moveDirector = new MoveDirector<>(scoreDirector);
        var observedScore = new SimpleScore[1];
        var undoMove = moveDirector.executeTemporaryProducingUndoMove(move,
                score -> observedScore[0] = score.raw());

        assertSoftly(softly -> {
            // The consumer saw the score of the applied move.
            softly.assertThat(observedScore[0]).isEqualTo(SimpleScore.of(-1));
            // The returned undo move has already been applied - it is what undid the move.
            softly.assertThat(entity.getValue()).isEqualTo(goodValue);
        });

        // Replaying it is therefore only correct after the forward move has been re-applied,
        // which is the invariant exhaustive search backtracking relies on.
        moveDirector.execute(move);
        assertThat(entity.getValue()).isEqualTo(badValue);
        moveDirector.execute(undoMove);
        assertThat(entity.getValue()).isEqualTo(goodValue);
    }

    // ************************************************************************
    // Temporary moves undone on failure
    // ************************************************************************

    @Test
    void executeTemporaryUndoingOnFailure() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel().genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);
        var previousScore = solutionDescriptor.<SimpleScore> getScore(solution);

        Move<TestdataSolution> move = solutionView -> solutionView.changeVariable(variableMetaModel, entity, badValue);
        var moveDirector = new MoveDirector<>(scoreDirector);
        var result = moveDirector.executeTemporaryUndoingOnFailure(move, sol -> {
            // The score is calculated while the move is applied, so the previous score must be restored afterwards.
            scoreDirector.calculateScore();
            return sol.getEntityList().getFirst().getValue().getCode();
        });

        assertSoftly(softly -> {
            softly.assertThat(result).isEqualTo("bad");
            softly.assertThat(entity.getValue()).isEqualTo(goodValue);
            softly.assertThat(solutionDescriptor.<SimpleScore> getScore(solution)).isEqualTo(previousScore);
        });
    }

    @Test
    void executeTemporaryUndoingOnFailureUndoesMoveWhenPostprocessorThrows() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel().genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);
        var previousScore = solutionDescriptor.<SimpleScore> getScore(solution);

        Move<TestdataSolution> move = solutionView -> solutionView.changeVariable(variableMetaModel, entity, badValue);
        var moveDirector = new MoveDirector<>(scoreDirector);
        assertThatThrownBy(() -> moveDirector.executeTemporaryUndoingOnFailure(move, sol -> {
            scoreDirector.calculateScore();
            throw new IllegalStateException("Postprocessor failure.");
        })).isInstanceOf(IllegalStateException.class)
                .hasMessage("Postprocessor failure.")
                .hasNoSuppressedExceptions();

        assertSoftly(softly -> {
            softly.assertThat(entity.getValue()).isEqualTo(goodValue);
            softly.assertThat(solutionDescriptor.<SimpleScore> getScore(solution)).isEqualTo(previousScore);
            // The undo is complete: a fresh calculation agrees with the restored score.
            softly.assertThat(scoreDirector.calculateScore().raw()).isEqualTo(previousScore);
        });
    }

    @Test
    void executeTemporaryUndoingOnFailureDoesNotUndoMoveWhenPostprocessorThrowsError() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel().genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);

        Move<TestdataSolution> move = solutionView -> solutionView.changeVariable(variableMetaModel, entity, badValue);
        var moveDirector = new MoveDirector<>(scoreDirector);
        assertThatThrownBy(() -> moveDirector.executeTemporaryUndoingOnFailure(move, sol -> {
            throw new AssertionError("Postprocessor failure.");
        })).isInstanceOf(AssertionError.class)
                .hasMessage("Postprocessor failure.");

        // Only a RuntimeException has the move undone; the caller must treat the working solution as corrupted.
        assertThat(entity.getValue()).isEqualTo(badValue);
    }

    @Test
    void executeTemporaryUndoingOnFailureDoesNotUndoMoveThatThrows() {
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel().genuineEntity(TestdataEntity.class)
                .basicVariable("value", TestdataValue.class);

        var goodValue = new TestdataValue("good");
        var badValue = new TestdataValue("bad");
        var entity = new TestdataEntity("A", goodValue);
        var solution = new TestdataSolution("solution");
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(goodValue, badValue));

        var scoreDirector = buildScoreDirector(solutionDescriptor, solution);

        Move<TestdataSolution> move = solutionView -> {
            solutionView.changeVariable(variableMetaModel, entity, badValue);
            throw new IllegalStateException("Move failure.");
        };
        var moveDirector = new MoveDirector<>(scoreDirector);
        var postprocessorCalled = new AtomicBoolean();
        assertThatThrownBy(() -> moveDirector.executeTemporaryUndoingOnFailure(move, sol -> {
            postprocessorCalled.set(true);
            return null;
        })).isInstanceOf(IllegalStateException.class)
                .hasMessage("Move failure.");

        assertSoftly(softly -> {
            softly.assertThat(postprocessorCalled).isFalse();
            // The move may be half-applied, so it is deliberately not undone.
            softly.assertThat(entity.getValue()).isEqualTo(badValue);
        });
    }

    @Test
    void executeTemporaryUndoingOnFailureRunsPostprocessorOfStructurallyFlawedMove() {
        var solutionDescriptor = TestdataDependencyNoInconsistentFieldSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataDependencyNoInconsistentFieldEntity.class)
                .listVariable("values", TestdataDependencyNoInconsistentFieldValue.class);

        var e1 = new TestdataDependencyNoInconsistentFieldEntity("a");
        var b1 = new TestdataDependencyNoInconsistentFieldValue("b1");
        var b2 = new TestdataDependencyNoInconsistentFieldValue("b2");
        b2.setDependencies(List.of(b1));
        e1.setValues(new ArrayList<>(List.of(b1, b2)));
        var solution = new TestdataDependencyNoInconsistentFieldSolution(List.of(e1), List.of(b1, b2));

        var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                new TestdataDependencyNoInconsistentFieldConstraintProvider(), EnvironmentMode.FULL_ASSERT);
        var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
        scoreDirector.setWorkingSolution(solution);
        scoreDirector.calculateScore();
        var previousScore = solutionDescriptor.<HardSoftScore> getScore(solution);

        // Swapping the two values makes b2 (which depends on b1) precede b1, creating a dependency cycle.
        var move = Moves.swap(variableMetaModel, e1, 0, e1, 1);
        var moveDirector = new MoveDirector<>(scoreDirector);
        // The postprocessor runs while the solution is structurally flawed, and sees the structurally flawed score.
        var scoreDuringMove = moveDirector.executeTemporaryUndoingOnFailure(move, sol -> {
            assertThat(scoreDirector.isLastVariableUpdateSuccessful()).isFalse();
            assertThat(e1.getValues()).containsExactly(b2, b1);
            return scoreDirector.calculateScore();
        });

        assertSoftly(softly -> {
            softly.assertThat(scoreDuringMove.isStructurallyFlawed()).isTrue();
            softly.assertThat(e1.getValues()).containsExactly(b1, b2);
            softly.assertThat(solutionDescriptor.<HardSoftScore> getScore(solution)).isEqualTo(previousScore);
            // The undo also makes the score director sound again, so the caller can keep using it.
            softly.assertThat(scoreDirector.isLastVariableUpdateSuccessful()).isTrue();
            var scoreAfterUndo = scoreDirector.calculateScore();
            softly.assertThat(scoreAfterUndo.isStructurallyFlawed()).isFalse();
            softly.assertThat(scoreAfterUndo.raw()).isEqualTo(previousScore);
        });
    }

    @Test
    void executeTemporaryUndoingOnFailureReportsUndoFailure() {
        var solutionDescriptor = TestdataDependencyNoInconsistentFieldSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataDependencyNoInconsistentFieldEntity.class)
                .listVariable("values", TestdataDependencyNoInconsistentFieldValue.class);

        // No dependencies, so the swap is structurally sound.
        var e1 = new TestdataDependencyNoInconsistentFieldEntity("a");
        var b1 = new TestdataDependencyNoInconsistentFieldValue("b1");
        var b2 = new TestdataDependencyNoInconsistentFieldValue("b2");
        e1.setValues(new ArrayList<>(List.of(b1, b2)));
        var solution = new TestdataDependencyNoInconsistentFieldSolution(List.of(e1), List.of(b1, b2));

        var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                new TestdataDependencyNoInconsistentFieldConstraintProvider(), EnvironmentMode.FULL_ASSERT);
        var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
        scoreDirector.setWorkingSolution(solution);
        scoreDirector.calculateScore();

        // The swap's toString() reads the values at its indexes, which would throw once the list is emptied;
        // the error message calls toString(), so the swap is wrapped in a move which prints without reading the solution.
        var swap = Moves.swap(variableMetaModel, e1, 0, e1, 1);
        Move<TestdataDependencyNoInconsistentFieldSolution> move = swap::execute;
        var moveDirector = new MoveDirector<>(scoreDirector);
        // Emptying the list behind the move director makes the undo fail on stale indexes.
        assertThatThrownBy(() -> moveDirector.executeTemporaryUndoingOnFailure(move, sol -> {
            e1.getValues().clear();
            return null;
        })).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Undoing the move (" + move + ") failed")
                .hasCauseInstanceOf(IndexOutOfBoundsException.class);
    }

    @Test
    void executeTemporaryUndoingOnFailureKeepsPostprocessorFailureWhenUndoFails() {
        var solutionDescriptor = TestdataDependencyNoInconsistentFieldSolution.buildSolutionDescriptor();
        var variableMetaModel = solutionDescriptor.getMetaModel()
                .genuineEntity(TestdataDependencyNoInconsistentFieldEntity.class)
                .listVariable("values", TestdataDependencyNoInconsistentFieldValue.class);

        // No dependencies, so the swap is structurally sound.
        var e1 = new TestdataDependencyNoInconsistentFieldEntity("a");
        var b1 = new TestdataDependencyNoInconsistentFieldValue("b1");
        var b2 = new TestdataDependencyNoInconsistentFieldValue("b2");
        e1.setValues(new ArrayList<>(List.of(b1, b2)));
        var solution = new TestdataDependencyNoInconsistentFieldSolution(List.of(e1), List.of(b1, b2));

        var f = new BavetConstraintStreamScoreDirectorFactory<>(solutionDescriptor,
                new TestdataDependencyNoInconsistentFieldConstraintProvider(), EnvironmentMode.FULL_ASSERT);
        var scoreDirector = new BavetConstraintStreamScoreDirector.Builder<>(f, EnvironmentMode.FULL_ASSERT).build();
        scoreDirector.setWorkingSolution(solution);
        scoreDirector.calculateScore();

        // Wrapped as in executeTemporaryUndoingOnFailureReportsUndoFailure(), so that the message can print it.
        var swap = Moves.swap(variableMetaModel, e1, 0, e1, 1);
        Move<TestdataDependencyNoInconsistentFieldSolution> move = swap::execute;
        var moveDirector = new MoveDirector<>(scoreDirector);
        // Emptying the list behind the move director makes the undo fail on stale indexes.
        // The postprocessor's failure stays primary; the undo failure is suppressed.
        assertThatThrownBy(() -> moveDirector.executeTemporaryUndoingOnFailure(move, sol -> {
            e1.getValues().clear();
            throw new IllegalStateException("Postprocessor failure.");
        })).isInstanceOf(IllegalStateException.class)
                .hasMessage("Postprocessor failure.")
                .satisfies(e -> assertThat(e.getSuppressed()).singleElement()
                        .satisfies(suppressed -> assertThat(suppressed)
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("Undoing the move (")
                                .hasCauseInstanceOf(IndexOutOfBoundsException.class)));
    }
}
