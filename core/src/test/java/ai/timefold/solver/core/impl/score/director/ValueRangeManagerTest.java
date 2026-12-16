package ai.timefold.solver.core.impl.score.director;

import static ai.timefold.solver.core.testutil.PlannerAssert.assertNonNullCodesOfIterator;
import static ai.timefold.solver.core.testutil.PlannerAssert.assertReversedNonNullCodesOfIterator;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.TreeSet;

import ai.timefold.solver.core.api.domain.valuerange.ValueRange;
import ai.timefold.solver.core.config.heuristic.selector.common.decorator.SelectionSorterOrder;
import ai.timefold.solver.core.impl.domain.valuerange.descriptor.AbstractValueRangeDescriptor;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.ComparatorFactorySelectionSorter;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.ComparatorSelectionSorter;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.SelectionSorter;
import ai.timefold.solver.core.impl.util.MathUtils;
import ai.timefold.solver.core.testdomain.TestdataEntity;
import ai.timefold.solver.core.testdomain.TestdataObject;
import ai.timefold.solver.core.testdomain.TestdataSolution;
import ai.timefold.solver.core.testdomain.TestdataValue;
import ai.timefold.solver.core.testdomain.collection.TestdataSetBasedSolution;
import ai.timefold.solver.core.testdomain.composite.TestdataCompositeEntity;
import ai.timefold.solver.core.testdomain.composite.TestdataCompositeSolution;
import ai.timefold.solver.core.testdomain.list.TestdataListEntity;
import ai.timefold.solver.core.testdomain.list.TestdataListSolution;
import ai.timefold.solver.core.testdomain.list.composite.TestdataListCompositeEntity;
import ai.timefold.solver.core.testdomain.list.composite.TestdataListCompositeSolution;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListEntity;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListSolution;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListValue;
import ai.timefold.solver.core.testdomain.list.unassignedvar.composite.TestdataAllowsUnassignedCompositeListEntity;
import ai.timefold.solver.core.testdomain.list.unassignedvar.composite.TestdataAllowsUnassignedCompositeListSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingValue;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityWithArrayValueRange;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListSolutionWithArrayValueRange;
import ai.timefold.solver.core.testdomain.list.valuerange.composite.TestdataListCompositeEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.composite.TestdataListCompositeEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.TestdataListUnassignedEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.TestdataListUnassignedEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.composite.TestdataListUnassignedCompositeEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.composite.TestdataListUnassignedCompositeEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.sortedset.TestdataListUnassignedEntityProvidingSortedSetEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.sortedset.TestdataListUnassignedEntityProvidingSortedSetSolution;
import ai.timefold.solver.core.testdomain.unassignedvar.TestdataAllowsUnassignedEntity;
import ai.timefold.solver.core.testdomain.unassignedvar.TestdataAllowsUnassignedSolution;
import ai.timefold.solver.core.testdomain.unassignedvar.composite.TestdataAllowsUnassignedCompositeEntity;
import ai.timefold.solver.core.testdomain.unassignedvar.composite.TestdataAllowsUnassignedCompositeSolution;
import ai.timefold.solver.core.testdomain.valuerange.TestdataValueRangeEntity;
import ai.timefold.solver.core.testdomain.valuerange.TestdataValueRangeSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.TestdataEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.TestdataEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.composite.TestdataCompositeEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.composite.TestdataCompositeEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.unassignedvar.TestdataAllowsUnassignedEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.unassignedvar.TestdataAllowsUnassignedEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.unassignedvar.composite.TestdataAllowsUnassignedCompositeEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.unassignedvar.composite.TestdataAllowsUnassignedCompositeEntityProvidingSolution;

import org.assertj.core.data.Percentage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;

class ValueRangeManagerTest {

    // ************************************************************************
    // Assertion methods
    // ************************************************************************

    private <Solution_> void assertSolutionValueRangeSortingOrder(Solution_ solution,
            AbstractValueRangeDescriptor<Solution_> valueRangeDescriptor, List<String> allValues) {
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // Default order
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertNonNullCodesOfIterator(valueRange.createOriginalIterator(), allValues.toArray(String[]::new));

        // Desc comparator
        SelectionSorter<Solution_, TestdataObject> sorterComparator =
                new ComparatorSelectionSorter<>(Comparator.comparing(TestdataObject::getCode), SelectionSorterOrder.DESCENDING);
        var sortedValueRange =
                (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution, sorterComparator);
        assertReversedNonNullCodesOfIterator(sortedValueRange.createOriginalIterator(), allValues.toArray(String[]::new));
        assertThat(valueRange).isNotSameAs(sortedValueRange);

        // Asc comparator
        // Default order is still desc
        var otherValueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertReversedNonNullCodesOfIterator(otherValueRange.createOriginalIterator(), allValues.toArray(String[]::new));
        assertThat(otherValueRange).isSameAs(sortedValueRange);

        // Add the asc sorter
        SelectionSorter<Solution_, TestdataObject> sorterComparatorFactory =
                new ComparatorFactorySelectionSorter<>(sol -> Comparator.comparing(TestdataObject::getCode),
                        SelectionSorterOrder.ASCENDING);
        var otherSortedValueRange =
                (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution,
                        sorterComparatorFactory);
        assertNonNullCodesOfIterator(otherSortedValueRange.createOriginalIterator(), allValues.toArray(String[]::new));
        assertThat(otherSortedValueRange).isNotSameAs(otherValueRange);

        // Using the same sorter
        var anotherSortedValueRange =
                (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution,
                        sorterComparatorFactory);
        assertThat(otherSortedValueRange).isSameAs(anotherSortedValueRange);
    }

    private <Solution_, Entity_> void assertEntityValueRangeSortingOrder(Solution_ solution, Entity_ entity,
            AbstractValueRangeDescriptor<Solution_> valueRangeDescriptor, List<String> allValues) {
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // Default order
        var valueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertNonNullCodesOfIterator(valueRange.createOriginalIterator(), allValues.toArray(String[]::new));

        // Desc comparator
        SelectionSorter<Solution_, TestdataObject> sorterComparator =
                new ComparatorSelectionSorter<>(Comparator.comparing(TestdataObject::getCode), SelectionSorterOrder.DESCENDING);
        var sortedValueRange =
                (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity, sorterComparator);
        assertReversedNonNullCodesOfIterator(sortedValueRange.createOriginalIterator(), allValues.toArray(String[]::new));
        assertThat(valueRange).isNotSameAs(sortedValueRange);

        // Asc comparator
        // Default order is still desc
        var otherValueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertReversedNonNullCodesOfIterator(otherValueRange.createOriginalIterator(), allValues.toArray(String[]::new));
        assertThat(otherValueRange).isSameAs(sortedValueRange);

        // Add the asc sorter
        SelectionSorter<Solution_, TestdataObject> sorterComparatorFactory =
                new ComparatorFactorySelectionSorter<>(sol -> Comparator.comparing(TestdataObject::getCode),
                        SelectionSorterOrder.ASCENDING);
        var otherSortedValueRange =
                (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity,
                        sorterComparatorFactory);
        assertNonNullCodesOfIterator(otherSortedValueRange.createOriginalIterator(), allValues.toArray(String[]::new));
        assertThat(otherSortedValueRange).isNotSameAs(otherValueRange);

        // Using the same sorter
        var anotherSortedValueRange =
                (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity,
                        sorterComparatorFactory);
        assertThat(otherSortedValueRange).isSameAs(anotherSortedValueRange);
    }

    // ************************************************************************
    // Value ranges from the solution
    // ************************************************************************

    @Test
    void extractValueFromSolutionUnassignedBasicVariable() {
        var solution = TestdataAllowsUnassignedSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataAllowsUnassignedEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will add the null value
        // 2 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(3);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(3);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(2);
    }

    @Test
    void sortValueFromSolutionUnassignedBasicVariable() {
        var solution = TestdataAllowsUnassignedSolution.generateSolution(6, 1);
        var valueRangeDescriptor = TestdataAllowsUnassignedEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromSolutionCompositeUnassignedBasicVariable() {
        var solution = TestdataAllowsUnassignedCompositeSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataAllowsUnassignedCompositeEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value
        // valueRange1 [v1, v2] -> 2 distinct values
        // valueRange2 [v3, v4] -> 2 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(5);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(5);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(4);
    }

    @Test
    void sortValueFromSolutionCompositeUnassignedBasicVariable() {
        var solution = TestdataAllowsUnassignedCompositeSolution.generateSolution(3, 1);
        var valueRangeDescriptor = TestdataAllowsUnassignedCompositeEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        // 3 values per range
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromSolutionAssignedBasicVariable() {
        var solution = TestdataSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value
        // 2 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(2);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(2);
    }

    @Test
    void sortValueFromSolutionAssignedBasicVariable() {
        var solution = TestdataSolution.generateSolution(6, 1);
        var valueRangeDescriptor = TestdataEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromSolutionCompositeAssignedBasicVariable() {
        var solution = TestdataCompositeSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataCompositeSolution.buildSolutionDescriptor()
                .findEntityDescriptor(TestdataCompositeEntity.class)
                .getGenuineVariableDescriptor("value")
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value
        // valueRange1 [v0, v1] -> 2 distinct values
        // valueRange2 [v2, v3] -> 2 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(4);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(4);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(4);
    }

    @Test
    void sortValueFromSolutionCompositeAssignedBasicVariable() {
        var solution = TestdataCompositeSolution.generateSolution(3, 1);
        var valueRangeDescriptor = TestdataCompositeSolution.buildSolutionDescriptor()
                .findEntityDescriptor(TestdataCompositeEntity.class)
                .getGenuineVariableDescriptor("value")
                .getValueRangeDescriptor();
        // 3 values per range
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromSolutionUnassignedListVariable() {
        var solution = TestdataAllowsUnassignedValuesListSolution.generateUninitializedSolution(2, 2);
        var valueRangeDescriptor = TestdataAllowsUnassignedValuesListEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value because it is a list variable
        // 2 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(2);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(2);
    }

    @Test
    void sortValueFromSolutionUnassignedListVariable() {
        var solution = TestdataAllowsUnassignedValuesListSolution.generateUninitializedSolution(6, 2);
        var valueRangeDescriptor = TestdataAllowsUnassignedValuesListEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromSolutionCompositeUnassignedListVariable() {
        var solution = TestdataAllowsUnassignedCompositeListSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataAllowsUnassignedCompositeListEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        var solutionDescriptor = TestdataAllowsUnassignedCompositeListSolution.buildSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value because it is a list variable
        // valueRange1 [v1, v2] -> 2 distinct values
        // valueRange2 [v3, v4] -> 2 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(4);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(4);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(4);
    }

    @Test
    void sortValueFromSolutionCompositeUnassignedListVariable() {
        var solution = TestdataAllowsUnassignedCompositeListSolution.generateSolution(3, 2);
        var valueRangeDescriptor = TestdataAllowsUnassignedCompositeListEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        // 3 values per range
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromSolutionAssignedListVariable() {
        var solution = TestdataListSolution.generateUninitializedSolution(2, 2);
        var valueRangeDescriptor = TestdataListSolution.buildSolutionDescriptor()
                .findEntityDescriptor(TestdataListEntity.class)
                .getGenuineVariableDescriptor("valueList")
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value
        // 2 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(2);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(2);
    }

    @Test
    void sortValueFromSolutionAssignedListVariable() {
        var solution = TestdataListSolution.generateUninitializedSolution(6, 2);
        var valueRangeDescriptor = TestdataListSolution.buildSolutionDescriptor()
                .findEntityDescriptor(TestdataListEntity.class)
                .getGenuineVariableDescriptor("valueList")
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromSolutionCompositeAssignedListVariable() {
        var solution = TestdataListCompositeSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataListCompositeEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value
        // valueRange1 [v0, v1] -> 2 distinct values
        // valueRange2 [v2, v3] -> 2 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(4);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(4);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(4);
    }

    @Test
    void sortValueFromSolutionCompositeAssignedListVariable() {
        var solution = TestdataListCompositeSolution.generateSolution(3, 2);
        var valueRangeDescriptor = TestdataListCompositeEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        // 3 values per range
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    // ************************************************************************
    // Value ranges from entities
    // ************************************************************************

    @Test
    void extractValueFromEntityUnassignedBasicVariable() {
        var solution = TestdataAllowsUnassignedEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataAllowsUnassignedEntityProvidingEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will add the null value
        // Two entities: e1(v1, v2) and e2(v1, v3) -> 3 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(4);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(4);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(3);

        // The value range manager will add the null value
        // e1(v1, v2) -> 2 distinct values
        var entity = solution.getEntityList().getFirst();
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(3);
        var entityValueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertThat(entityValueRange.getSize()).isEqualTo(3);

        // Fetching from the descriptor does not include the null value
        var otherEntityValueRange = (ValueRange<?>) valueRangeDescriptor.extractValuesFromEntity(solution, entity);
        assertThat(otherEntityValueRange.getSize()).isEqualTo(2);
    }

    @Test
    void sortValueFromEntityUnassignedBasicVariable() {
        var solution = TestdataAllowsUnassignedEntityProvidingSolution.generateUninitializedSolution(6, 2);
        var valueRangeDescriptor = TestdataAllowsUnassignedEntityProvidingEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        // 3 values per entity
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(0), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(1), valueRangeDescriptor,
                List.of("Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromEntityCompositeUnassignedBasicVariable() {
        var solution = TestdataAllowsUnassignedCompositeEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataAllowsUnassignedCompositeEntityProvidingEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will add the null value
        // e1([v1, v2], [v1, v4]) -> 3 distinct values
        // e2([v1, v3], [v1, v5]) -> 3 distinct values
        // The composite range returns all distinct values from both ranges -> 6 values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(6);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(6);

        // Fetching from the descriptor does include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(5);

        // The value range manager will add the null value
        // e1([v1, v2], [v1, v3]) -> 4 distinct values
        var entity = solution.getEntityList().getFirst();
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(4);
        var entityValueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertThat(entityValueRange.getSize()).isEqualTo(4);

        // Fetching from the descriptor does include the null value
        var otherEntityValueRange = (ValueRange<?>) valueRangeDescriptor.extractValuesFromEntity(solution, entity);
        assertThat(otherEntityValueRange.getSize()).isEqualTo(3);
    }

    @Test
    void sortValueFromEntityCompositeUnassignedBasicVariable() {
        var solution = TestdataAllowsUnassignedCompositeEntityProvidingSolution.generateSolution(6, 2);
        var valueRangeDescriptor = TestdataAllowsUnassignedCompositeEntityProvidingEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(0), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2", "Generated Value 3", "Generated Value 4",
                        "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(1), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2", "Generated Value 3", "Generated Value 4",
                        "Generated Value 5"));
    }

    @Test
    void extractValueFromEntityAssignedBasicVariable() {
        var solution = TestdataEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataEntityProvidingEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will add the null value
        // Two entities: e1(v1, v2) and e2(v1, v3) -> 3 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(3);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(3);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(3);

        // The value range manager will add the null value
        // e1(v1, v2) -> 2 distinct values
        var entity = solution.getEntityList().getFirst();
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(2);
        var entityValueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertThat(entityValueRange.getSize()).isEqualTo(2);

        // Fetching from the descriptor does not include the null value
        var otherEntityValueRange = (ValueRange<?>) valueRangeDescriptor.extractValuesFromEntity(solution, entity);
        assertThat(otherEntityValueRange.getSize()).isEqualTo(2);
    }

    @Test
    void sortValueFromEntityAssignedBasicVariable() {
        var solution = TestdataEntityProvidingSolution.generateUninitializedSolution(6, 2);
        var valueRangeDescriptor = TestdataEntityProvidingEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(0), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(1), valueRangeDescriptor,
                List.of("Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromEntityCompositeAssignedBasicVariable() {
        var solution = TestdataCompositeEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataCompositeEntityProvidingEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value
        // e1([v1, v2], [v1, v4]) -> 3 distinct values
        // e2([v1, v3], [v1, v5]) -> 3 distinct values
        // The composite range returns all distinct values from both ranges -> 5 values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(5);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(5);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(5);

        // The value range manager will not add the null value
        // e1([v1, v2], [v1, v4]) -> 3 distinct values
        // The composite range returns all distinct values from both ranges -> 3 values
        var entity = solution.getEntityList().getFirst();
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(3);
        var entityValueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertThat(entityValueRange.getSize()).isEqualTo(3);

        // Fetching from the descriptor does not include the null value
        var otherEntityValueRange = (ValueRange<?>) valueRangeDescriptor.extractValuesFromEntity(solution, entity);
        assertThat(otherEntityValueRange.getSize()).isEqualTo(3);
    }

    @Test
    void sortValueFromEntityCompositeAssignedBasicVariable() {
        var solution = TestdataCompositeEntityProvidingSolution.generateSolution(6, 2);
        var valueRangeDescriptor = TestdataCompositeEntityProvidingEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(0), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2", "Generated Value 3", "Generated Value 4",
                        "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(1), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2", "Generated Value 3", "Generated Value 4",
                        "Generated Value 5"));
    }

    @Test
    void extractValueFromEntityUnassignedListVariable() {
        var solution = TestdataListUnassignedEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataListUnassignedEntityProvidingEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value because it is a list variable
        // Two entities: e1(v1, v2) and e2(v1, v3) -> 3 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(3);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(3);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(3);

        // The value range manager will not add the null value because it is a list variable
        // e1(v1, v2) -> 2 distinct values
        var entity = solution.getEntityList().getFirst();
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(2);
        var entityValueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertThat(entityValueRange.getSize()).isEqualTo(2);

        // Fetching from the descriptor does not include the null value
        var otherEntityValueRange = (ValueRange<?>) valueRangeDescriptor.extractValuesFromEntity(solution, entity);
        assertThat(otherEntityValueRange.getSize()).isEqualTo(2);
    }

    @Test
    void sortValueFromEntityUnassignedListVariable() {
        var solution = TestdataListUnassignedEntityProvidingSolution.generateSolution(6, 2);
        var valueRangeDescriptor = TestdataListUnassignedEntityProvidingEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(0), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(1), valueRangeDescriptor,
                List.of("Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromEntityCompositeUnassignedListVariable() {
        var solution = TestdataListUnassignedCompositeEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataListUnassignedCompositeEntityProvidingEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value because it is a list variable
        // e1([v1, v2], [v1, v3]) -> 3 distinct values
        // e2([v1, v4], [v1, v5]) -> 3 distinct values
        // The composite range returns all distinct values -> 5 values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(5);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(5);

        // Fetching from the descriptor does not include the null value
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(5);

        // The value range manager will not add the null value because it is a list variable
        // e1([v1, v2], [v1, v3]) -> 3 distinct values
        // The composite range returns all distinct values from both ranges -> 3 values
        var entity = solution.getEntityList().getFirst();
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(3);
        var entityValueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertThat(entityValueRange.getSize()).isEqualTo(3);

        // Fetching from the descriptor does not include the null value
        var otherEntityValueRange = (ValueRange<?>) valueRangeDescriptor.extractValuesFromEntity(solution, entity);
        assertThat(otherEntityValueRange.getSize()).isEqualTo(3);
    }

    @Test
    void sortValueFromEntityCompositeUnassignedListVariable() {
        var solution = TestdataListUnassignedCompositeEntityProvidingSolution.generateSolution(6, 2);
        var valueRangeDescriptor = TestdataListUnassignedCompositeEntityProvidingEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(0), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2", "Generated Value 3", "Generated Value 4",
                        "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(1), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2", "Generated Value 3", "Generated Value 4",
                        "Generated Value 5"));
    }

    @Test
    void extractValueFromEntityAssignedListVariable() {
        var solution = TestdataListEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataListEntityProvidingEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value because it is a list variable
        // Two entities: e1(v1, v2) and e2(v1, v3) -> 3 distinct values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(3);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(3);

        // Fetching from the descriptor does not include the null value because it is a list variable
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(3);

        // The value range manager will not add the null value because it is a list variable
        // e1(v1, v2) -> 2 distinct values
        var entity = solution.getEntityList().getFirst();
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(2);
        var entityValueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertThat(entityValueRange.getSize()).isEqualTo(2);

        // Fetching from the descriptor does not include the null value
        var otherEntityValueRange = (ValueRange<?>) valueRangeDescriptor.extractValuesFromEntity(solution, entity);
        assertThat(otherEntityValueRange.getSize()).isEqualTo(2);
    }

    @Test
    void sortValueFromEntityAssignedListVariable() {
        var solution = TestdataListEntityProvidingSolution.generateSolution(6, 2, false);
        var valueRangeDescriptor = TestdataListEntityProvidingEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(0), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(1), valueRangeDescriptor,
                List.of("Generated Value 3", "Generated Value 4", "Generated Value 5"));
    }

    @Test
    void extractValueFromEntityCompositeAssignedListVariable() {
        var solution = TestdataListCompositeEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataListCompositeEntityProvidingEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The value range manager will not add the null value because it is a list variable
        // e1([v1, v2], [v1, v3]) -> 3 distinct values
        // e2([v1, v4], [v1, v5]) -> 3 distinct values
        // The composite range returns all distinct values from both ranges -> 5 values
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(5);
        var valueRange = (ValueRange<?>) valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        assertThat(valueRange.getSize()).isEqualTo(5);

        // Fetching from the descriptor does not include the null value because it is a list variable
        var otherValueRange = (ValueRange<?>) valueRangeDescriptor.extractAllValues(solution);
        assertThat(otherValueRange.getSize()).isEqualTo(5);

        // The value range manager will add the null value because it is a list variable
        // e1([v1, v2], [v1, v3]) -> 3 distinct values
        // The composite range returns all distinct values from both ranges -> 3 values
        var entity = solution.getEntityList().getFirst();
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(3);
        var entityValueRange = (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
        assertThat(entityValueRange.getSize()).isEqualTo(3);

        // Fetching from the descriptor does not include the null value
        var otherEntityValueRange = (ValueRange<?>) valueRangeDescriptor.extractValuesFromEntity(solution, entity);
        assertThat(otherEntityValueRange.getSize()).isEqualTo(3);
    }

    @Test
    void sortValueFromEntityCompositeAssignedListVariable() {
        var solution = TestdataListCompositeEntityProvidingSolution.generateSolution(6, 2);
        var valueRangeDescriptor = TestdataListCompositeEntityProvidingEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        assertSolutionValueRangeSortingOrder(solution, valueRangeDescriptor, List.of("Generated Value 0", "Generated Value 1",
                "Generated Value 2", "Generated Value 3", "Generated Value 4", "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(0), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2", "Generated Value 3", "Generated Value 4",
                        "Generated Value 5"));
        assertEntityValueRangeSortingOrder(solution, solution.getEntityList().get(1), valueRangeDescriptor,
                List.of("Generated Value 0", "Generated Value 1", "Generated Value 2", "Generated Value 3", "Generated Value 4",
                        "Generated Value 5"));
    }

    // ************************************************************************
    // Deduplication
    // ************************************************************************

    @Test
    void deduplicationForSolution() {
        var valueCount = 3;
        var entityCount = 3;
        var solutionDescriptor = TestdataAllowsUnassignedValuesListSolution.buildSolutionDescriptor();
        var valueRangeDescriptor =
                TestdataAllowsUnassignedValuesListEntity.buildVariableDescriptorForValueList().getValueRangeDescriptor();
        var solution = TestdataAllowsUnassignedValuesListSolution.generateUninitializedSolution(valueCount, entityCount);

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        var valueRange =
                (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, solution.getEntityList().get(0));
        assertNonNullCodesOfIterator(valueRange.createOriginalIterator(),
                solution.getValueList().stream().map(TestdataAllowsUnassignedValuesListValue::getCode).toArray(String[]::new));
        var otherValueRange =
                (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, solution.getEntityList().get(1));
        assertThat(valueRange).isSameAs(otherValueRange);
        var yetAnotherValueRange =
                (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, solution.getEntityList().get(2));
        assertThat(yetAnotherValueRange).isSameAs(otherValueRange);
    }

    @Test
    void entitySharesSolutionValueRange() {
        var solutionDescriptor = TestdataAllowsUnassignedValuesListSolution.buildSolutionDescriptor();
        var valueRangeDescriptor =
                TestdataAllowsUnassignedValuesListEntity.buildVariableDescriptorForValueList().getValueRangeDescriptor();
        var solution = TestdataAllowsUnassignedValuesListSolution.generateUninitializedSolution(3, 3);
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        SelectionSorter<TestdataAllowsUnassignedValuesListSolution, TestdataObject> sorter =
                new ComparatorSelectionSorter<>(Comparator.comparing(TestdataObject::getCode), SelectionSorterOrder.DESCENDING);

        var solutionValueRange = valueRangeManager.getFromSolution(valueRangeDescriptor, solution);
        for (var entity : solution.getEntityList()) {
            assertThat(valueRangeManager.getFromEntity(valueRangeDescriptor, entity)).isSameAs(solutionValueRange);
        }
        var sortedSolutionValueRange = valueRangeManager.getFromSolution(valueRangeDescriptor, solution, sorter);
        for (var entity : solution.getEntityList()) {
            assertThat(valueRangeManager.getFromEntity(valueRangeDescriptor, entity, sorter))
                    .isSameAs(sortedSolutionValueRange);
        }
    }

    @Test
    void deduplicationForEntity() {
        var valueCount = 3;
        var entityCount = 3;
        var solutionDescriptor = TestdataListEntityProvidingSolution.buildSolutionDescriptor();
        var valueRangeDescriptor =
                TestdataListEntityProvidingEntity.buildVariableDescriptorForValueList().getValueRangeDescriptor();
        var solution = TestdataListEntityProvidingSolution.generateSolution(valueCount, entityCount, true);

        // One entity with a different range
        solution.getEntityList().get(2).getValueRange().removeFirst();

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // Entity 0 and Entity 1
        var valueRange =
                (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, solution.getEntityList().get(0));
        assertNonNullCodesOfIterator(valueRange.createOriginalIterator(),
                solution.getValueList().stream().map(TestdataListEntityProvidingValue::getCode).toArray(String[]::new));
        var otherValueRange =
                (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, solution.getEntityList().get(1));
        assertThat(valueRange).isSameAs(otherValueRange);

        // Entity 2
        var yetAnotherValueRange =
                (ValueRange<?>) valueRangeManager.getFromEntity(valueRangeDescriptor, solution.getEntityList().get(2));
        assertThat(yetAnotherValueRange).isNotSameAs(otherValueRange);

        // Sorting data
        SelectionSorter<TestdataListEntityProvidingSolution, TestdataObject> sorterComparator =
                new ComparatorSelectionSorter<>(Comparator.comparing(TestdataObject::getCode), SelectionSorterOrder.DESCENDING);
        valueRange = valueRangeManager.getFromEntity(valueRangeDescriptor, solution.getEntityList().get(0), sorterComparator);
        otherValueRange =
                valueRangeManager.getFromEntity(valueRangeDescriptor, solution.getEntityList().get(1), sorterComparator);
        assertThat(valueRange).isSameAs(otherValueRange);
        yetAnotherValueRange =
                valueRangeManager.getFromEntity(valueRangeDescriptor, solution.getEntityList().get(2), sorterComparator);
        assertThat(yetAnotherValueRange).isNotSameAs(otherValueRange);
    }

    // ************************************************************************
    // Counting values on the solution
    // ************************************************************************

    @Test
    void countOnSolutionCachesTheValueRange() {
        var solution = TestdataSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        var v1 = solution.getValueList().get(0);
        var v2 = solution.getValueList().get(1);
        var v3 = new TestdataValue("v3");

        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
        // Counting built the value range, which is kept until reset: the provider is not read again.
        solution.setValueList(List.of(v1, v2, v3));
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
        assertThat(valueRangeManager.getFromSolution(valueRangeDescriptor, solution).getSize()).isEqualTo(2);
        // A reset forgets the value range.
        solution.setValueList(List.of(v1));
        valueRangeManager.reset(solution);
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(1);
        solution.setValueList(List.of(v1, v2));
        valueRangeManager.reset(null);
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
    }

    @Test
    void countOnSolutionCallsTheProviderOnce() {
        var solution = spy(TestdataSolution.generateSolution(2, 2));
        var valueRangeDescriptor = TestdataEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        for (var i = 0; i < 3; i++) {
            assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
        }
        verify(solution, times(1)).getValueList();
    }

    @Test
    void countOnSolutionCachedSortedValueRange() {
        var solution = TestdataSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        SelectionSorter<TestdataSolution, TestdataObject> sorter =
                new ComparatorSelectionSorter<>(Comparator.comparing(TestdataObject::getCode), SelectionSorterOrder.DESCENDING);
        valueRangeManager.getFromSolution(valueRangeDescriptor, solution, sorter);

        solution.setValueList(List.of(solution.getValueList().getFirst()));
        // A sorted value range is cached as well, so the count comes from it.
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
    }

    @Test
    void countOnSolutionAddsNullValue() {
        var solution = TestdataAllowsUnassignedSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataAllowsUnassignedEntity.buildVariableDescriptorForValue()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor))
                .isEqualTo(3); // 2 values and the null value.
    }

    @Test
    void countOnSolutionValidatesElements() {
        var solution = TestdataSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        solution.setValueList(Arrays.asList(solution.getValueList().getFirst(), null));

        // Counting builds the value range, which validates the elements.
        assertThatThrownBy(() -> valueRangeManager.countOnSolution(valueRangeDescriptor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("with an element that is null");
    }

    @Test
    void countOnSolutionFailsOnSetWithUndefinedIterationOrder() {
        var solutionDescriptor = TestdataSetBasedSolution.buildSolutionDescriptor();
        var valueRangeDescriptor = solutionDescriptor.findEntityDescriptorOrFail(TestdataEntity.class)
                .getGenuineVariableDescriptor("value").getValueRangeDescriptor();
        var solution = new TestdataSetBasedSolution("s1");
        solution.setValueSet(new HashSet<>(List.of(new TestdataValue("v1"), new TestdataValue("v2"))));
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        assertThatThrownBy(() -> valueRangeManager.countOnSolution(valueRangeDescriptor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("with undefined iteration order")
                .hasMessageContaining("Use a SequencedSet");
    }

    @Test
    void countOnSolutionFailsOnNullInSortedSetWithNullFriendlyComparator() {
        var solutionDescriptor = TestdataSetBasedSolution.buildSolutionDescriptor();
        var valueRangeDescriptor = solutionDescriptor.findEntityDescriptorOrFail(TestdataEntity.class)
                .getGenuineVariableDescriptor("value").getValueRangeDescriptor();
        var solution = new TestdataSetBasedSolution("s1");
        var valueSet = new TreeSet<>(Comparator.nullsFirst(Comparator.comparing(TestdataValue::getCode)));
        valueSet.add(new TestdataValue("v1"));
        valueSet.add(null);
        solution.setValueSet(valueSet);
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        assertThatThrownBy(() -> valueRangeManager.countOnSolution(valueRangeDescriptor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("with a null element");
    }

    @Test
    void countOnSolutionAcceptsAnySequencedSet() {
        var solutionDescriptor = TestdataSetBasedSolution.buildSolutionDescriptor();
        var valueRangeDescriptor = solutionDescriptor.findEntityDescriptorOrFail(TestdataEntity.class)
                .getGenuineVariableDescriptor("value").getValueRangeDescriptor();
        var solution = new TestdataSetBasedSolution("s1");
        // Neither a SortedSet nor a LinkedHashSet, but its iteration order is defined.
        solution.setValueSet(Collections.unmodifiableSequencedSet(
                new LinkedHashSet<>(List.of(new TestdataValue("v1"), new TestdataValue("v2")))));
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
    }

    @Test
    void countOnSolutionFailsOnNullValueRange() {
        var solution = TestdataSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        solution.setValueList(null);

        assertThatThrownBy(() -> valueRangeManager.countOnSolution(valueRangeDescriptor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must not return a null valueRangeObject");
    }

    @Test
    void countOnSolutionFromEntitiesDeduplicatesValues() {
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var v3 = new TestdataValue("v3");
        var solution = new TestdataEntityProvidingSolution("s1");
        solution.setEntityList(List.of(new TestdataEntityProvidingEntity("e1", List.of(v1, v2)),
                new TestdataEntityProvidingEntity("e2", List.of(v2, v3))));
        var valueRangeDescriptor = TestdataEntityProvidingEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The values of all entities, without the duplicate v2.
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(3);
    }

    // ************************************************************************
    // Counting values on entities
    // ************************************************************************

    @Test
    void countOnEntityDoesNotCacheTheValueRange() {
        var solution = TestdataEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataEntityProvidingEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        var entity = solution.getEntityList().getFirst();
        var v1 = entity.getValueRange().get(0);
        var v2 = entity.getValueRange().get(1);
        var v3 = new TestdataValue("v3");

        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(2);
        // Not cached: the next count reads the provider again.
        entity.setValueRange(List.of(v1, v2, v3));
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(3);
        // Once the value range is cached, the count comes from the cached value range.
        assertThat(valueRangeManager.getFromEntity(valueRangeDescriptor, entity).getSize()).isEqualTo(3);
        entity.setValueRange(List.of(v1));
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(3);
    }

    @Test
    void countOnEntityWithSolutionValueRangeCallsTheProviderOnce() {
        var solution = spy(TestdataSolution.generateSolution(2, 3));
        var valueRangeDescriptor = TestdataEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // The solution's value range is the same for every entity.
        for (var entity : solution.getEntityList()) {
            assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(2);
        }
        assertThat(valueRangeManager.countOnSolution(valueRangeDescriptor)).isEqualTo(2);
        verify(solution, times(1)).getValueList();
    }

    @Test
    void countOnEntityFailsBeforeReset() {
        var solution = TestdataSolution.generateSolution(2, 2);
        var valueRangeDescriptor = TestdataEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = new ValueRangeManager<>(solutionDescriptor);
        var entity = solution.getEntityList().getFirst();

        assertThatThrownBy(() -> valueRangeManager.countOnEntity(valueRangeDescriptor, entity))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("requested before the working solution is known");
    }

    @Test
    void countOnEntityCachedPlaceholder() {
        var solution = TestdataEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataEntityProvidingEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        var e1 = solution.getEntityList().get(0);
        var e2 = solution.getEntityList().get(1);
        e2.setValueRange(List.copyOf(e1.getValueRange()));
        valueRangeManager.getFromEntity(valueRangeDescriptor, e1);
        valueRangeManager.getFromEntity(valueRangeDescriptor, e2); // Equal contents: e2 is a placeholder for e1.

        e2.setValueRange(List.of(e1.getValueRange().getFirst()));
        // The count comes from e1's cached value range, not from e2's provider.
        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, e2)).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void countOnEntityValidatesElements(boolean nullFirst) {
        var solution = TestdataEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataEntityProvidingEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        var entity = solution.getEntityList().getFirst();
        var value = entity.getValueRange().getFirst();
        entity.setValueRange(nullFirst ? Arrays.asList(null, value) : Arrays.asList(value, null));

        // Counting runs the same checks as building the value range, without building it.
        assertThatThrownBy(() -> valueRangeManager.countOnEntity(valueRangeDescriptor, entity))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("with an element that is null");
    }

    @Test
    void countOnEntityFailsOnNullValueRange() {
        var solution = TestdataEntityProvidingSolution.generateSolution();
        var valueRangeDescriptor = TestdataEntityProvidingEntity.buildVariableDescriptorForValue().getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        var entity = solution.getEntityList().getFirst();
        entity.setValueRange(null);

        assertThatThrownBy(() -> valueRangeManager.countOnEntity(valueRangeDescriptor, entity))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must not return a null valueRangeObject");
    }

    @Test
    void countOnEntitySortedSet() {
        var solution = TestdataListUnassignedEntityProvidingSortedSetSolution.generateSolution();
        var valueRangeDescriptor = TestdataListUnassignedEntityProvidingSortedSetEntity.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var countingValueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        var cachingValueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        for (var entity : solution.getEntityList()) {
            var expectedSize = cachingValueRangeManager.getFromEntity(valueRangeDescriptor, entity).getSize();
            assertThat(countingValueRangeManager.countOnEntity(valueRangeDescriptor, entity))
                    .isEqualTo(expectedSize)
                    .isEqualTo(entity.getValueRange().size()); // List variables never add the null value.
        }
    }

    @Test
    void countOnEntityArrayOnSolution() {
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var v3 = new TestdataValue("v3");
        var solution = new TestdataListSolutionWithArrayValueRange();
        solution.setValueArray(new TestdataValue[] { v1, v2, v3 });
        var entity = new TestdataListEntityWithArrayValueRange("e1", v1);
        solution.setEntity(entity);
        var valueRangeDescriptor = TestdataListEntityWithArrayValueRange.buildVariableDescriptorForValueList()
                .getValueRangeDescriptor();
        var solutionDescriptor = valueRangeDescriptor.getVariableDescriptor().getEntityDescriptor().getSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        assertThat(valueRangeManager.countOnEntity(valueRangeDescriptor, entity)).isEqualTo(3);
        assertThat(valueRangeManager.getFromEntity(valueRangeDescriptor, entity).getSize()).isEqualTo(3);
    }

    // ************************************************************************
    // Initialization statistics
    // ************************************************************************

    @Test
    void countEntities() {
        var valueCount = 10;
        var entityCount = 3;
        var solution = TestdataListSolution.generateInitializedSolution(valueCount, entityCount);
        var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        var initializationStats = valueRangeManager.getInitializationStatistics();
        assertThat(initializationStats.genuineEntityCount()).isEqualTo(entityCount);
        assertThat(initializationStats.shadowEntityCount()).isEqualTo(valueCount);
    }

    @Test
    void countUninitializedVariables() {
        var valueCount = 10;
        var entityCount = 3;
        var solution = TestdataSolution.generateSolution(valueCount, entityCount);
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        var initializationStats = valueRangeManager.getInitializationStatistics();
        assertThat(initializationStats.uninitializedVariableCount()).isZero();

        solution.getEntityList().getFirst().setValue(null);
        valueRangeManager.reset(solution);

        initializationStats = valueRangeManager.getInitializationStatistics();
        assertThat(initializationStats.uninitializedVariableCount()).isOne();

        solution.getEntityList().forEach(entity -> entity.setValue(null));
        valueRangeManager.reset(solution);

        initializationStats = valueRangeManager.getInitializationStatistics();
        assertThat(initializationStats.uninitializedVariableCount()).isEqualTo(entityCount);
    }

    @Test
    void countAssignedListValues() {
        var valueCount = 10;
        var entityCount = 3;
        var solution = TestdataListSolution.generateInitializedSolution(valueCount, entityCount);
        var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        assertThat(valueRangeManager.getInitializationStatistics().assignedListValueCount()).isEqualTo(valueCount);

        var valueList = solution.getEntityList().getFirst().getValueList();
        var unassignedValueCount = valueList.size();
        valueList.forEach(value -> {
            value.setEntity(null);
            value.setIndex(null);
        });
        valueList.clear();
        valueRangeManager.reset(solution);

        assertThat(valueRangeManager.getInitializationStatistics().assignedListValueCount())
                .isEqualTo(valueCount - unassignedValueCount);
    }

    @Test
    void statisticsSkipReachableValues() {
        var solution = TestdataAllowsUnassignedValuesListSolution.generateUninitializedSolution(10, 3);
        var solutionDescriptor = TestdataAllowsUnassignedValuesListSolution.buildSolutionDescriptor();
        var valueRangeManager = spy(ValueRangeManager.of(solutionDescriptor, solution));

        var initializationStatistics = valueRangeManager.getInitializationStatistics();
        assertThat(initializationStatistics.unassignedValueCount()).isZero();
        assertThat(initializationStatistics.assignedListValueCount()).isZero();
        verify(valueRangeManager, never()).countOnSolution(any());
        verify(valueRangeManager, never()).getReachableValues(any());

        // The problem size statistics are computed on request.
        assertThat(valueRangeManager.getProblemSizeStatistics().approximateValueCount()).isEqualTo(10);
        verify(valueRangeManager, never()).getReachableValues(any());
    }

    @Test
    void countUnassignedValues() {
        var valueCount = 10;
        var entityCount = 3;
        var solution = TestdataListSolution.generateInitializedSolution(valueCount, entityCount);
        var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        var initializationStats = valueRangeManager.getInitializationStatistics();
        assertThat(initializationStats.unassignedValueCount()).isZero();

        var valueList = solution.getEntityList().getFirst().getValueList();
        var unassignedValueCount = valueList.size();
        assertThat(valueList).hasSizeGreaterThan(10 / 3);
        valueList.forEach(value -> {
            value.setEntity(null);
            value.setIndex(null);
        });
        valueList.clear();
        valueRangeManager.reset(solution);

        initializationStats = valueRangeManager.getInitializationStatistics();
        assertThat(initializationStats.unassignedValueCount()).isEqualTo(unassignedValueCount);
    }

    // ************************************************************************
    // Problem scale
    // ************************************************************************

    @Test
    void problemSizeStatisticsCallTheSolutionProviderOnce() {
        var solution = spy(TestdataSolution.generateSolution(5, 1000));
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);

        // Every entity needs the size of the solution's value range; it is read once.
        assertThat(valueRangeManager.getProblemSizeStatistics().approximateValueCount()).isEqualTo(5);
        verify(solution, times(1)).getValueList();
    }

    @Test
    void problemSizeStatisticsValidateEntityValueRanges() {
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var solution = new TestdataEntityProvidingSolution("s1");
        // The entity is unassigned, so only the statistics read its value range, which ends with null.
        solution.setEntityList(List.of(new TestdataEntityProvidingEntity("e1", Arrays.asList(v1, v2, null))));
        var valueRangeManager = ValueRangeManager.of(TestdataEntityProvidingSolution.buildSolutionDescriptor(), solution);

        assertThatThrownBy(valueRangeManager::getProblemSizeStatistics)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("with an element that is null");
    }

    @Test
    void problemSizeStatisticsCallEachEntityProviderOnce() {
        var solution = TestdataEntityProvidingSolution.generateSolution(50, 10);
        var entityList = solution.getEntityList().stream()
                .map(Mockito::spy)
                .toList();
        solution.setEntityList(entityList);
        var valueRangeManager = ValueRangeManager.of(TestdataEntityProvidingSolution.buildSolutionDescriptor(), solution);

        // Each entity's value range is counted once, for both the value count and the problem scale.
        assertThat(valueRangeManager.getProblemSizeStatistics().approximateValueCount()).isEqualTo(50);
        for (var entity : entityList) {
            verify(entity, times(1)).getValueRange();
        }
    }

    @Test
    void problemScaleBasic() {
        var valueCount = 10;
        var entityCount = 20;
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var solution = TestdataSolution.generateSolution(valueCount, entityCount);

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(entityCount);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(entityCount);
            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount()).isEqualTo(valueCount);
            softly.assertThat(valueRangeManager.getStatistics().getProblemScale())
                    .isEqualTo(20.0);
        });
    }

    @Test
    void emptyProblemScale() {
        var valueCount = 27;
        var entityCount = 27;
        var solutionDescriptor = TestdataSolution.buildSolutionDescriptor();
        var solution = TestdataSolution.generateSolution(valueCount, entityCount);
        solution.getValueList().clear();

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(entityCount);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(entityCount);
            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount()).isEqualTo(0);
            softly.assertThat(valueRangeManager.getStatistics().getProblemScale())
                    .isEqualTo(0);
        });
    }

    @Test
    void emptyProblemScaleAllowsUnassigned() {
        var valueCount = 27;
        var entityCount = 27;
        var solutionDescriptor = TestdataAllowsUnassignedSolution.buildSolutionDescriptor();
        var solution = TestdataAllowsUnassignedSolution.generateSolution(valueCount, entityCount);
        solution.getValueList().clear();

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(entityCount);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(entityCount);
            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount()).isEqualTo(1);
            softly.assertThat(valueRangeManager.getStatistics().getProblemScale())
                    .isEqualTo(0);
        });
    }

    @Test
    void problemScaleMultipleValueRanges() {
        var solutionDescriptor = TestdataValueRangeSolution.buildSolutionDescriptor();
        var solution = new TestdataValueRangeSolution("Solution");
        solution.setEntityList(List.of(new TestdataValueRangeEntity("A")));

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        final var entityCount = 1L;
        final var valueCount = 3L;
        final var variableCount = 8L;
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(entityCount);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(entityCount * variableCount);
            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount())
                    .isEqualTo(variableCount * valueCount);
            softly.assertThat(valueRangeManager.getStatistics().getProblemScale())
                    .isCloseTo(Math.log10(Math.pow(valueCount, variableCount)), Percentage.withPercentage(1.0));
        });
    }

    @Test
    void basicVariableProblemScaleEntityProvidingValueRange() {
        var solutionDescriptor = TestdataAllowsUnassignedEntityProvidingSolution.buildSolutionDescriptor();
        var solution = new TestdataAllowsUnassignedEntityProvidingSolution("Solution");
        var v1 = new TestdataValue("1");
        var v2 = new TestdataValue("2");
        solution.setEntityList(List.of(
                new TestdataAllowsUnassignedEntityProvidingEntity("A",
                        List.of(v1, v2)),
                new TestdataAllowsUnassignedEntityProvidingEntity("B",
                        List.of(v1, v2, new TestdataValue("3")))));

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(2L);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(2L);

            // Add 1 to the value range sizes, since the value range allows unassigned
            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount()).isEqualTo(3L + 4L);
            softly.assertThat(valueRangeManager.getStatistics().getProblemScale())
                    .isCloseTo(Math.log10(3 * 4), Percentage.withPercentage(1.0));
        });
    }

    @Test
    void listVariableProblemScaleEntityProvidingValueRange() {
        var solutionDescriptor = TestdataListEntityProvidingSolution.buildSolutionDescriptor();
        var solution = new TestdataListEntityProvidingSolution();
        var v1 = new TestdataListEntityProvidingValue("1");
        var v2 = new TestdataListEntityProvidingValue("2");
        solution.setEntityList(List.of(
                new TestdataListEntityProvidingEntity("e1", List.of(v1, v2)),
                new TestdataListEntityProvidingEntity("e2", List.of(v1, v2, new TestdataListEntityProvidingValue("3")))));

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(2L);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(2L);

            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount()).isEqualTo(2L + 3L);
            // 100% of the possible positions for v1 are valid,
            // 100% of the possible positions for v2 are valid,
            // 50% of the possible positions for v3 are valid,
            // So the actual problem scale would be half the total permutation count.
            softly.assertThat(
                    // Use pow to get the approximate number of combinations
                    Math.pow(10, (valueRangeManager.getStatistics().getProblemScale())))
                    // There should be 12 possible combinations
                    // (total ways to split 3 values across 2 lists = 24, half of that is 12)
                    .isCloseTo(12.0, Percentage.withPercentage(1.0));
        });
    }

    @Test
    void problemScaleSingleEntityProvidingSingleValueRange() {
        var solutionDescriptor = TestdataAllowsUnassignedEntityProvidingSolution.buildSolutionDescriptor();
        var solution = new TestdataAllowsUnassignedEntityProvidingSolution("Solution");

        var v1 = new TestdataValue("1");
        solution.setEntityList(List.of(
                new TestdataAllowsUnassignedEntityProvidingEntity("A",
                        List.of(v1))));

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(1L);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(1L);

            // Add 1 to the value range sizes, since the value range allows unassigned
            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount()).isEqualTo(2L);
            softly.assertThat(valueRangeManager.getStatistics().getProblemScale())
                    .isCloseTo(Math.log10(2), Percentage.withPercentage(1.0));
        });
    }

    @Test
    void problemScaleList() {
        var valueCount = 500;
        var entityCount = 20;
        var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
        var solution = TestdataListSolution.generateUninitializedSolution(valueCount, entityCount);

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(entityCount);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(entityCount);
            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount()).isEqualTo(valueCount);
            softly.assertThat(valueRangeManager.getStatistics().getProblemScale())
                    .isCloseTo(MathUtils.getPossibleArrangementsScaledApproximateLog(MathUtils.LOG_PRECISION, 10, 500, 20)
                            / (double) MathUtils.LOG_PRECISION, Percentage.withPercentage(1.0));
        });
    }

    @Test
    void problemScaleSingleEntityWithAssignedValues() {
        var valueCount = 1;
        var entityCount = 1;
        var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
        var solution = TestdataListSolution.generateUninitializedSolution(valueCount, entityCount);

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(entityCount);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(entityCount);
            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount()).isEqualTo(valueCount);
            softly.assertThat(valueRangeManager.getStatistics().getProblemScale()).isEqualTo(0.0);
        });
    }

    @Test
    void problemScaleSingleEntityWithUnassignedValues() {
        var valueCount = 1;
        var entityCount = 1;
        var solutionDescriptor = TestdataAllowsUnassignedValuesListSolution.buildSolutionDescriptor();
        var solution = TestdataAllowsUnassignedValuesListSolution.generateUninitializedSolution(valueCount, entityCount);

        var valueRangeManager = ValueRangeManager.of(solutionDescriptor, solution);
        assertSoftly(softly -> {
            softly.assertThat(solutionDescriptor.getGenuineEntityCount(solution)).isEqualTo(entityCount);
            softly.assertThat(solutionDescriptor.getGenuineVariableCount(solution)).isEqualTo(entityCount);
            softly.assertThat(valueRangeManager.getStatistics().getApproximateValueCount()).isEqualTo(valueCount);
            softly.assertThat(valueRangeManager.getStatistics().getProblemScale())
                    .isCloseTo(Math.log10(2), Percentage.withPercentage(1.0));
        });
    }

    // ************************************************************************
    // Movable entities and values
    // ************************************************************************

    @Test
    void movableListsRequireWorkingSolution() {
        var solutionDescriptor = TestdataListSolution.buildSolutionDescriptor();
        var valueRangeManager = new ValueRangeManager<>(solutionDescriptor);
        var listVariableDescriptor = solutionDescriptor.getListVariableDescriptor();
        var entityDescriptor = listVariableDescriptor.getEntityDescriptor();
        assertThatThrownBy(() -> valueRangeManager.getMovableEntityList(entityDescriptor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("movable entities");
        assertThatThrownBy(() -> valueRangeManager.getMovableValueList(listVariableDescriptor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("movable values");
    }

}
