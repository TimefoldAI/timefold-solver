package ai.timefold.solver.core.testdomain.shadow.mixed_list_chain;

import java.util.List;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;

@PlanningSolution
public class TestdataMixedListChainSolution {

    public static SolutionDescriptor<TestdataMixedListChainSolution> buildSolutionDescriptor() {
        return SolutionDescriptor.buildSolutionDescriptor(TestdataMixedListChainSolution.class,
                TestdataMixedListChainVehicle.class, TestdataMixedListChainVisit.class);
    }

    @PlanningEntityCollectionProperty
    List<TestdataMixedListChainVehicle> vehicles;

    @PlanningEntityCollectionProperty
    @ValueRangeProvider
    List<TestdataMixedListChainVisit> visits;

    @ValueRangeProvider
    List<Integer> delays;

    @PlanningScore
    SimpleScore score;

    public TestdataMixedListChainSolution() {
    }

    public TestdataMixedListChainSolution(List<TestdataMixedListChainVehicle> vehicles,
            List<TestdataMixedListChainVisit> visits, List<Integer> delays) {
        this.vehicles = vehicles;
        this.visits = visits;
        this.delays = delays;
    }

    public List<TestdataMixedListChainVehicle> getVehicles() {
        return vehicles;
    }

    public List<TestdataMixedListChainVisit> getVisits() {
        return visits;
    }

    public List<Integer> getDelays() {
        return delays;
    }

    public SimpleScore getScore() {
        return score;
    }

    public void setScore(SimpleScore score) {
        this.score = score;
    }
}
