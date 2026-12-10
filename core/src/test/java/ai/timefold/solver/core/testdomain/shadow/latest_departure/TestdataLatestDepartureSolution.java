package ai.timefold.solver.core.testdomain.shadow.latest_departure;

import java.util.List;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;

@PlanningSolution
public class TestdataLatestDepartureSolution {

    public static SolutionDescriptor<TestdataLatestDepartureSolution> buildSolutionDescriptor() {
        return SolutionDescriptor.buildSolutionDescriptor(TestdataLatestDepartureSolution.class,
                TestdataLatestDepartureVehicle.class, TestdataLatestDepartureVisit.class);
    }

    @PlanningEntityCollectionProperty
    List<TestdataLatestDepartureVehicle> vehicles;

    @PlanningEntityCollectionProperty
    @ValueRangeProvider
    List<TestdataLatestDepartureVisit> visits;

    @PlanningScore
    SimpleScore score;

    public TestdataLatestDepartureSolution() {
    }

    public TestdataLatestDepartureSolution(List<TestdataLatestDepartureVehicle> vehicles,
            List<TestdataLatestDepartureVisit> visits) {
        this.vehicles = vehicles;
        this.visits = visits;
    }

    public List<TestdataLatestDepartureVehicle> getVehicles() {
        return vehicles;
    }

    public List<TestdataLatestDepartureVisit> getVisits() {
        return visits;
    }

    public SimpleScore getScore() {
        return score;
    }

    public void setScore(SimpleScore score) {
        this.score = score;
    }
}
