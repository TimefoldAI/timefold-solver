package ai.timefold.solver.core.testdomain.list.valuerangeonly;

import java.util.List;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.testdomain.list.TestdataListEntity;
import ai.timefold.solver.core.testdomain.list.TestdataListSolution;
import ai.timefold.solver.core.testdomain.list.TestdataListValue;

/**
 * Like {@link TestdataListSolution},
 * but the values, which have shadow variables, are only reachable through the {@link ValueRangeProvider}:
 * no {@link PlanningEntityCollectionProperty} holds them.
 */
@PlanningSolution
public class TestdataListValueRangeOnlySolution {

    public static SolutionDescriptor<TestdataListValueRangeOnlySolution> buildSolutionDescriptor() {
        return SolutionDescriptor.buildSolutionDescriptor(
                TestdataListValueRangeOnlySolution.class,
                TestdataListEntity.class,
                TestdataListValue.class);
    }

    public static ListVariableDescriptor<TestdataListValueRangeOnlySolution> buildVariableDescriptorForValueList() {
        return buildSolutionDescriptor().getListVariableDescriptor();
    }

    private List<TestdataListValue> valueList;
    private List<TestdataListEntity> entityList;
    private SimpleScore score;

    @ValueRangeProvider(id = "valueRange")
    public List<TestdataListValue> getValueList() {
        return valueList;
    }

    public void setValueList(List<TestdataListValue> valueList) {
        this.valueList = valueList;
    }

    @PlanningEntityCollectionProperty
    public List<TestdataListEntity> getEntityList() {
        return entityList;
    }

    public void setEntityList(List<TestdataListEntity> entityList) {
        this.entityList = entityList;
    }

    @PlanningScore
    public SimpleScore getScore() {
        return score;
    }

    public void setScore(SimpleScore score) {
        this.score = score;
    }

}
