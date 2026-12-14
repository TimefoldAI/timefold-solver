package ai.timefold.solver.core.testdomain.shadow.latest_departure;

import java.util.ArrayList;
import java.util.List;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.variable.PlanningListVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.testdomain.TestdataObject;

/**
 * Departs as late as its deadline allows, so its departure time, which its visits read,
 * depends on the duration of its visits: a loop through its visits as a whole,
 * but not through any single visit variable.
 */
@PlanningEntity
public class TestdataLatestDepartureVehicle extends TestdataObject {

    int deadline;

    @PlanningListVariable(allowsUnassignedValues = true)
    List<TestdataLatestDepartureVisit> visits = new ArrayList<>();

    @ShadowVariable(supplierName = "totalDurationSupplier")
    Integer totalDuration;

    @ShadowVariable(supplierName = "departureTimeSupplier")
    Integer departureTime;

    public TestdataLatestDepartureVehicle() {
    }

    public TestdataLatestDepartureVehicle(String code, int deadline) {
        super(code);
        this.deadline = deadline;
    }

    @ShadowSources("visits[].cumulativeDuration")
    public Integer totalDurationSupplier() {
        return visits.isEmpty() ? 0 : visits.getLast().getCumulativeDuration();
    }

    @ShadowSources("totalDuration")
    public Integer departureTimeSupplier() {
        return totalDuration == null ? null : deadline - totalDuration;
    }

    public List<TestdataLatestDepartureVisit> getVisits() {
        return visits;
    }

    public void setVisits(List<TestdataLatestDepartureVisit> visits) {
        this.visits = visits;
    }

    public Integer getTotalDuration() {
        return totalDuration;
    }

    public void setTotalDuration(Integer totalDuration) {
        this.totalDuration = totalDuration;
    }

    public Integer getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(Integer departureTime) {
        this.departureTime = departureTime;
    }
}
