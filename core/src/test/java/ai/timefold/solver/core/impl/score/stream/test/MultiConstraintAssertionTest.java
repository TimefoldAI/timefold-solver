package ai.timefold.solver.core.impl.score.stream.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

import ai.timefold.solver.core.api.score.HardSoftScore;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;
import ai.timefold.solver.core.api.score.stream.test.ConstraintVerifier;
import ai.timefold.solver.core.testdomain.TestdataValue;
import ai.timefold.solver.core.testdomain.common.TestdataSortableValue;
import ai.timefold.solver.core.testdomain.constraintverifier.TestdataConstraintVerifierConstraintProvider;
import ai.timefold.solver.core.testdomain.constraintverifier.TestdataConstraintVerifierExtendedSolution;
import ai.timefold.solver.core.testdomain.constraintverifier.TestdataConstraintVerifierFirstEntity;
import ai.timefold.solver.core.testdomain.constraintverifier.TestdataConstraintVerifierSecondEntity;
import ai.timefold.solver.core.testdomain.list.TestdataListEntity;
import ai.timefold.solver.core.testdomain.list.TestdataListSolution;
import ai.timefold.solver.core.testdomain.list.TestdataListValue;
import ai.timefold.solver.core.testdomain.list.pinned.noshadows.TestdataPinnedNoShadowsListEntity;
import ai.timefold.solver.core.testdomain.list.pinned.noshadows.TestdataPinnedNoShadowsListSolution;
import ai.timefold.solver.core.testdomain.list.pinned.noshadows.TestdataPinnedNoShadowsListValue;
import ai.timefold.solver.core.testdomain.list.sort.comparator.TestdataListSortableEntity;
import ai.timefold.solver.core.testdomain.list.sort.comparator.TestdataListSortableSolution;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListEntity;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListSolution;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListValue;
import ai.timefold.solver.core.testdomain.shadow.basic.TestdataBasicVarEntity;
import ai.timefold.solver.core.testdomain.shadow.basic.TestdataBasicVarSolution;
import ai.timefold.solver.core.testdomain.shadow.basic.TestdataBasicVarValue;
import ai.timefold.solver.core.testdomain.shadow.multiplelistener.TestdataListMultipleShadowVariableConstraintProvider;
import ai.timefold.solver.core.testdomain.shadow.multiplelistener.TestdataListMultipleShadowVariableEntity;
import ai.timefold.solver.core.testdomain.shadow.multiplelistener.TestdataListMultipleShadowVariableSolution;
import ai.timefold.solver.core.testdomain.shadow.multiplelistener.TestdataListMultipleShadowVariableValue;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MultiConstraintAssertionTest {

    @Test
    void updateShadowVariablesListSingleSolution() {
        var constraintVerifier = ConstraintVerifier.build(new TestdataListMultipleShadowVariableConstraintProvider(),
                TestdataListMultipleShadowVariableSolution.class,
                TestdataListMultipleShadowVariableEntity.class,
                TestdataListMultipleShadowVariableValue.class);

        var solution = TestdataListMultipleShadowVariableSolution.generateSolution(1, 1);
        assertThatCode(() -> constraintVerifier.verifyThat()
                .givenSolution(solution)
                .settingAllShadowVariables()
                .scores(SimpleScore.of(10))) // -10 + 20
                .doesNotThrowAnyException();
    }

    @Test
    void checksScore() {
        var constraintVerifier = ConstraintVerifier.build(new TestdataConstraintVerifierConstraintProvider(),
                TestdataConstraintVerifierExtendedSolution.class,
                TestdataConstraintVerifierFirstEntity.class,
                TestdataConstraintVerifierSecondEntity.class);

        var solution = TestdataConstraintVerifierExtendedSolution.generateSolution(4, 5);

        assertThatCode(() -> constraintVerifier.verifyThat()
                .givenSolution(solution)
                .scores(HardSoftScore.of(-15, 3), "There should be no penalties"))
                .doesNotThrowAnyException();
        assertThatCode(() -> constraintVerifier.verifyThat()
                .givenSolution(solution)
                .scores(HardSoftScore.of(1, 1), "There should be penalties"))
                .hasMessageContaining("There should be penalties");
    }

    @Test
    void getScoreReturnsTypedScoreWithGivenFacts() {
        var constraintVerifier = ConstraintVerifier.build(new TestdataConstraintVerifierConstraintProvider(),
                TestdataConstraintVerifierExtendedSolution.class,
                TestdataConstraintVerifierFirstEntity.class,
                TestdataConstraintVerifierSecondEntity.class);
        var entity = new TestdataConstraintVerifierFirstEntity("entity1", new TestdataValue());

        HardSoftScore score = constraintVerifier
                .verifyThat()
                .given(entity)
                .getScore();

        assertThat(score).isNotNull();
        assertThat(score).isInstanceOf(HardSoftScore.class);

        assertThat(score.hardScore()).isEqualTo(-5);
        assertThat(score.softScore()).isEqualTo(2);
    }

    @Test
    void getScoreEnablesRelativeComparisonWithGivenFacts() {
        var constraintVerifier = ConstraintVerifier.build(new TestdataConstraintVerifierConstraintProvider(),
                TestdataConstraintVerifierExtendedSolution.class,
                TestdataConstraintVerifierFirstEntity.class,
                TestdataConstraintVerifierSecondEntity.class);
        // Scenario A: 1 entity
        var entityA = new TestdataConstraintVerifierFirstEntity("A", new TestdataValue());

        // Scenario B: 2 entities
        var entityB1 = new TestdataConstraintVerifierFirstEntity("B1", new TestdataValue());
        var entityB2 = new TestdataConstraintVerifierFirstEntity("B2", new TestdataValue());

        HardSoftScore scoreA = constraintVerifier
                .verifyThat()
                .given(entityA)
                .getScore();
        HardSoftScore scoreB = constraintVerifier
                .verifyThat()
                .given(entityB1, entityB2)
                .getScore();

        assertThat(scoreA).isGreaterThan(scoreB);
    }

    @Test
    void listVarUnassignedWhileAllowsUnassigned() {
        var constraintVerifier = ConstraintVerifier.build(new TestdataAllowsUnassignedListConstraintProvider(),
                TestdataAllowsUnassignedValuesListSolution.class,
                TestdataAllowsUnassignedValuesListEntity.class,
                TestdataAllowsUnassignedValuesListValue.class);

        var value1 = new TestdataAllowsUnassignedValuesListValue("v1");
        var value2 = new TestdataAllowsUnassignedValuesListValue("v2");
        var entity = new TestdataAllowsUnassignedValuesListEntity("eA");
        entity.setValueList(Collections.singletonList(value1));
        value1.setIndex(0);
        value1.setEntity(entity);
        var solution = new TestdataAllowsUnassignedValuesListSolution();
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(value1, value2));

        assertThatCode(() -> constraintVerifier
                .verifyThat()
                .givenSolution(solution)
                .scores(SimpleScore.of(-3), "There should be no penalties"))
                .doesNotThrowAnyException();
        assertThatCode(() -> constraintVerifier
                .verifyThat()
                .givenSolution(solution)
                .scores(SimpleScore.of(-2), "There should be penalties"))
                .hasMessageContaining("There should be penalties");
    }

    private static final class TestdataAllowsUnassignedListConstraintProvider implements ConstraintProvider {

        @Override
        public Constraint @NonNull [] defineConstraints(@NonNull ConstraintFactory constraintFactory) {
            return new Constraint[] {
                    penalizeEveryAssignedValue(constraintFactory),
                    penalizeEveryValue(constraintFactory)
            };
        }

        private Constraint penalizeEveryAssignedValue(ConstraintFactory constraintFactory) {
            return constraintFactory.forEach(TestdataAllowsUnassignedValuesListValue.class)
                    .penalize(SimpleScore.ONE)
                    .asConstraint("Penalize every unassigned value");
        }

        private Constraint penalizeEveryValue(ConstraintFactory constraintFactory) {
            return constraintFactory.forEachIncludingUnassigned(TestdataAllowsUnassignedValuesListValue.class)
                    .penalize(SimpleScore.ONE)
                    .asConstraint("Penalize every value");
        }

    }

    @Test
    void listVarUnassignedWhileDisallowsUnassigned() {
        var constraintVerifier = ConstraintVerifier.build(new TestdataDisallowsUnassignedListConstraintProvider(),
                TestdataListSolution.class,
                TestdataListEntity.class,
                TestdataListValue.class);

        var value1 = new TestdataListValue("v1");
        var value2 = new TestdataListValue("v2");
        var entity = new TestdataListEntity("eA", value1);
        value1.setIndex(0);
        value1.setEntity(entity);
        var solution = new TestdataListSolution();
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(value1, value2));

        assertThatCode(() -> constraintVerifier
                .verifyThat()
                .givenSolution(solution)
                .scores(SimpleScore.of(-3), "There should be no penalties"))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void withoutSolutionValidationAcceptsListsLargerThanValueRange(boolean settingAllShadowVariables) {
        // The list values are problem facts, so values outside of the value range are in no entity collection legally.
        var constraintVerifier = ConstraintVerifier.build(new TestdataListSizeConstraintProvider(),
                TestdataListSortableSolution.class,
                TestdataListSortableEntity.class);
        // The value range [v1] is smaller than the list [v1, x].
        var v1 = new TestdataSortableValue("v1", 0);
        var entity = new TestdataListSortableEntity("e1", 0);
        entity.setValueList(List.of(v1, new TestdataSortableValue("x", 0)));
        var solution = new TestdataListSortableSolution();
        solution.setValueList(List.of(v1));
        solution.setEntityList(List.of(entity));

        assertThatCode(() -> {
            var assertion = constraintVerifier.verifyThat()
                    .givenSolution(solution)
                    .withoutSolutionValidation();
            (settingAllShadowVariables ? assertion.settingAllShadowVariables() : assertion)
                    .scores(HardSoftScore.ofSoft(-2));
        }).doesNotThrowAnyException();
    }

    private static final class TestdataListSizeConstraintProvider implements ConstraintProvider {

        @Override
        public Constraint @NonNull [] defineConstraints(@NonNull ConstraintFactory constraintFactory) {
            return new Constraint[] {
                    constraintFactory.forEach(TestdataListSortableEntity.class)
                            .penalize(HardSoftScore.ONE_SOFT, entity -> entity.getValueList().size())
                            .asConstraint("Penalize list size")
            };
        }
    }

    private static final class TestdataDisallowsUnassignedListConstraintProvider implements ConstraintProvider {

        @Override
        public Constraint @NonNull [] defineConstraints(@NonNull ConstraintFactory constraintFactory) {
            return new Constraint[] {
                    penalizeEveryAssignedValue(constraintFactory),
                    penalizeEveryValue(constraintFactory)
            };
        }

        private Constraint penalizeEveryAssignedValue(ConstraintFactory constraintFactory) {
            return constraintFactory.forEach(TestdataListValue.class)
                    .penalize(SimpleScore.ONE)
                    .asConstraint("Penalize every unassigned value");
        }

        private Constraint penalizeEveryValue(ConstraintFactory constraintFactory) {
            return constraintFactory.forEachIncludingUnassigned(TestdataListValue.class)
                    .penalize(SimpleScore.ONE)
                    .asConstraint("Penalize every value");
        }

    }

    @Test
    void listVarUnassignedWhileDisallowsUnassigned_noInverseRelationShadowVar() {
        var constraintVerifier =
                ConstraintVerifier.build(new TestdataDisallowsUnassignedListWithoutInverseShadowVarConstraintProvider(),
                        TestdataPinnedNoShadowsListSolution.class,
                        TestdataPinnedNoShadowsListEntity.class,
                        TestdataPinnedNoShadowsListValue.class);

        var value1 = new TestdataPinnedNoShadowsListValue("v1");
        var value2 = new TestdataPinnedNoShadowsListValue("v2");
        var entity = new TestdataPinnedNoShadowsListEntity("eA", value1);
        value1.setIndex(0);
        var solution = new TestdataPinnedNoShadowsListSolution();
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(value1, value2));

        assertThatCode(() -> constraintVerifier
                .verifyThat()
                .givenSolution(solution)
                .scores(SimpleScore.of(-3), "There should be no penalties"))
                .doesNotThrowAnyException();
    }

    private static final class TestdataDisallowsUnassignedListWithoutInverseShadowVarConstraintProvider
            implements ConstraintProvider {

        @Override
        public Constraint @NonNull [] defineConstraints(@NonNull ConstraintFactory constraintFactory) {
            return new Constraint[] {
                    penalizeEveryAssignedValue(constraintFactory),
                    penalizeEveryValue(constraintFactory)
            };
        }

        private Constraint penalizeEveryAssignedValue(ConstraintFactory constraintFactory) {
            return constraintFactory.forEach(TestdataPinnedNoShadowsListValue.class)
                    .penalize(SimpleScore.ONE)
                    .asConstraint("Penalize every unassigned value");
        }

        private Constraint penalizeEveryValue(ConstraintFactory constraintFactory) {
            return constraintFactory.forEachIncludingUnassigned(TestdataPinnedNoShadowsListValue.class)
                    .penalize(SimpleScore.ONE)
                    .asConstraint("Penalize every value");
        }

    }

    @Test
    void withoutSolutionValidation() {
        var constraintVerifier = ConstraintVerifier.build(new TestdataConstraintVerifierConstraintProvider(),
                TestdataConstraintVerifierExtendedSolution.class,
                TestdataConstraintVerifierFirstEntity.class,
                TestdataConstraintVerifierSecondEntity.class);

        var entity = new TestdataConstraintVerifierFirstEntity("e1", new TestdataValue("outside"));
        var solution = new TestdataConstraintVerifierExtendedSolution("s1");
        solution.setValueList(Collections.emptyList());
        solution.setStringValueList(Collections.emptyList());
        solution.setEntityList(List.of(entity));
        solution.setSecondEntityList(Collections.emptyList());

        assertThatThrownBy(() -> constraintVerifier.verifyThat()
                .givenSolution(solution)
                .scores(HardSoftScore.of(-5, 2)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("outside of the related value range");

        assertThatCode(() -> constraintVerifier.verifyThat()
                .givenSolution(solution)
                .withoutSolutionValidation()
                .scores(HardSoftScore.of(-5, 2)))
                .doesNotThrowAnyException();
    }

    @Test
    void withoutSolutionValidationFailsOnEntityValueNotInSolution() {
        var constraintVerifier = ConstraintVerifier.build(new TestdataBasicVarShadowConstraintProvider(),
                TestdataBasicVarSolution.class,
                TestdataBasicVarEntity.class,
                TestdataBasicVarValue.class);

        var value = new TestdataBasicVarValue("outside", Duration.ofDays(3));
        var entity = new TestdataBasicVarEntity("e1", value);
        var solution = new TestdataBasicVarSolution(List.of(entity), Collections.emptyList(), Collections.emptyList());

        assertThatThrownBy(() -> constraintVerifier.verifyThat()
                .givenSolution(solution)
                .settingAllShadowVariables()
                .scores(HardSoftScore.ofHard(-3)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("outside of the related value range");

        assertThatThrownBy(() -> constraintVerifier.verifyThat()
                .givenSolution(solution)
                .withoutSolutionValidation()
                .settingAllShadowVariables()
                .scores(HardSoftScore.ofHard(-3)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("is a planning entity, but it is not in the solution's entity collections");
    }

    private static final class TestdataBasicVarShadowConstraintProvider implements ConstraintProvider {

        @Override
        public Constraint @NonNull [] defineConstraints(@NonNull ConstraintFactory constraintFactory) {
            return new Constraint[] {
                    penalizeDurationInDays(constraintFactory)
            };
        }

        private Constraint penalizeDurationInDays(ConstraintFactory constraintFactory) {
            return constraintFactory.forEach(TestdataBasicVarEntity.class)
                    .penalize(HardSoftScore.ONE_HARD, entity -> (int) entity.getDurationInDays())
                    .asConstraint("Penalize duration in days");
        }
    }

}
