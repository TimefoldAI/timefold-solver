package ai.timefold.solver.core.testdomain.shadow.simple_list_fixed_loop;

import java.util.List;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;

@PlanningSolution
public class TestdataFixedLoopListSolution {

    public static SolutionDescriptor<TestdataFixedLoopListSolution> buildSolutionDescriptor() {
        return SolutionDescriptor.buildSolutionDescriptor(TestdataFixedLoopListSolution.class,
                TestdataFixedLoopListEntity.class, TestdataFixedLoopListValue.class);
    }

    @PlanningEntityCollectionProperty
    List<TestdataFixedLoopListEntity> entityList;

    @PlanningEntityCollectionProperty
    @ValueRangeProvider
    List<TestdataFixedLoopListValue> valueList;

    @PlanningScore
    SimpleScore score;

    public TestdataFixedLoopListSolution() {
    }

    public TestdataFixedLoopListSolution(List<TestdataFixedLoopListEntity> entityList,
            List<TestdataFixedLoopListValue> valueList) {
        this.entityList = entityList;
        this.valueList = valueList;
    }

    public List<TestdataFixedLoopListEntity> getEntityList() {
        return entityList;
    }

    public void setEntityList(List<TestdataFixedLoopListEntity> entityList) {
        this.entityList = entityList;
    }

    public List<TestdataFixedLoopListValue> getValueList() {
        return valueList;
    }

    public void setValueList(List<TestdataFixedLoopListValue> valueList) {
        this.valueList = valueList;
    }

    public SimpleScore getScore() {
        return score;
    }

    public void setScore(SimpleScore score) {
        this.score = score;
    }
}
