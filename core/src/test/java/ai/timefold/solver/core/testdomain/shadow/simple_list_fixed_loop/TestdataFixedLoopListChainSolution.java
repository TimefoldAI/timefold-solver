package ai.timefold.solver.core.testdomain.shadow.simple_list_fixed_loop;

import java.util.List;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;

@PlanningSolution
public class TestdataFixedLoopListChainSolution {

    public static SolutionDescriptor<TestdataFixedLoopListChainSolution> buildSolutionDescriptor() {
        return SolutionDescriptor.buildSolutionDescriptor(TestdataFixedLoopListChainSolution.class,
                TestdataFixedLoopListChainEntity.class, TestdataFixedLoopListValue.class);
    }

    @PlanningEntityCollectionProperty
    List<TestdataFixedLoopListChainEntity> entityList;

    @PlanningEntityCollectionProperty
    @ValueRangeProvider
    List<TestdataFixedLoopListValue> valueList;

    @PlanningScore
    SimpleScore score;

    public TestdataFixedLoopListChainSolution() {
    }

    public TestdataFixedLoopListChainSolution(List<TestdataFixedLoopListChainEntity> entityList,
            List<TestdataFixedLoopListValue> valueList) {
        this.entityList = entityList;
        this.valueList = valueList;
    }

    public List<TestdataFixedLoopListChainEntity> getEntityList() {
        return entityList;
    }

    public void setEntityList(List<TestdataFixedLoopListChainEntity> entityList) {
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
