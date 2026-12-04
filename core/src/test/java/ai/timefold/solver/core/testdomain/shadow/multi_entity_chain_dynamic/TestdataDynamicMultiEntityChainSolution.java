package ai.timefold.solver.core.testdomain.shadow.multi_entity_chain_dynamic;

import java.util.List;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;

@PlanningSolution
public class TestdataDynamicMultiEntityChainSolution {

    public static SolutionDescriptor<TestdataDynamicMultiEntityChainSolution> buildSolutionDescriptor() {
        return SolutionDescriptor.buildSolutionDescriptor(TestdataDynamicMultiEntityChainSolution.class,
                TestdataDynamicMultiEntityChainVehicle.class, TestdataDynamicMultiEntityChainVisit.class);
    }

    @PlanningEntityCollectionProperty
    @ValueRangeProvider
    List<TestdataDynamicMultiEntityChainVehicle> vehicles;

    @PlanningEntityCollectionProperty
    @ValueRangeProvider
    List<TestdataDynamicMultiEntityChainVisit> visits;

    @PlanningScore
    SimpleScore score;

    public TestdataDynamicMultiEntityChainSolution() {
    }

    public TestdataDynamicMultiEntityChainSolution(List<TestdataDynamicMultiEntityChainVehicle> vehicles,
            List<TestdataDynamicMultiEntityChainVisit> visits) {
        this.vehicles = vehicles;
        this.visits = visits;
    }

    public List<TestdataDynamicMultiEntityChainVehicle> getVehicles() {
        return vehicles;
    }

    public List<TestdataDynamicMultiEntityChainVisit> getVisits() {
        return visits;
    }

    public SimpleScore getScore() {
        return score;
    }

    public void setScore(SimpleScore score) {
        this.score = score;
    }
}
