package ai.timefold.solver.core.impl.score.director;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;

import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.testdomain.list.TestdataListSolution;
import ai.timefold.solver.core.testdomain.list.composite.TestdataListCompositeSolution;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListSolution;

import org.junit.jupiter.api.Test;

class ListValueRangeStatisticsTest {

    private static final long LOG_BASE = 10L;

    @Test
    void solutionValueRange() {
        var solution = TestdataListSolution.generateUninitializedSolution(7, 3);
        assertClosedFormMatchesReachableValues(TestdataListSolution.buildSolutionDescriptor(), solution,
                solution.getEntityList().size());
    }

    @Test
    void solutionValueRangeAllowsUnassignedValues() {
        var solution = TestdataAllowsUnassignedValuesListSolution.generateUninitializedSolution(7, 3);
        assertClosedFormMatchesReachableValues(TestdataAllowsUnassignedValuesListSolution.buildSolutionDescriptor(), solution,
                solution.getEntityList().size());
    }

    @Test
    void compositeSolutionValueRange() {
        var solution = TestdataListCompositeSolution.generateSolution(4, 3);
        assertClosedFormMatchesReachableValues(TestdataListCompositeSolution.buildSolutionDescriptor(), solution,
                solution.getEntityList().size());
    }

    @Test
    void compositeSolutionValueRangeWithSharedValues() {
        var solution = TestdataListCompositeSolution.generateSolution(4, 3);
        var secondValueList = new ArrayList<>(solution.getSecondValueList());
        secondValueList.addAll(solution.getFirstValueList().subList(0, 2));
        solution.setSecondValueList(secondValueList);
        assertClosedFormMatchesReachableValues(TestdataListCompositeSolution.buildSolutionDescriptor(), solution,
                solution.getEntityList().size());
    }

    private static <Solution_> void assertClosedFormMatchesReachableValues(SolutionDescriptor<Solution_> solutionDescriptor,
            Solution_ solution, int entityCount) {
        var listVariableDescriptor = solutionDescriptor.getListVariableDescriptor();
        var closedForm = new ListValueRangeStatistics<>(listVariableDescriptor,
                ValueRangeManager.of(solutionDescriptor, solution))
                .computeProblemScaleLogFromSolutionValueRange(LOG_BASE, entityCount);
        var fromReachableValues = new ListValueRangeStatistics<>(listVariableDescriptor,
                ValueRangeManager.of(solutionDescriptor, solution))
                .computeProblemScaleLogFromEntityValueRanges(LOG_BASE);
        assertThat(closedForm)
                .isPositive()
                .isEqualTo(fromReachableValues);
    }
}
