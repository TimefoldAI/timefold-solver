package ai.timefold.solver.core.testdomain.shadow.latest_departure;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.variable.InverseRelationShadowVariable;
import ai.timefold.solver.core.api.domain.variable.PreviousElementShadowVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.testdomain.TestdataObject;

@PlanningEntity
public class TestdataLatestDepartureVisit extends TestdataObject {

    @InverseRelationShadowVariable(sourceVariableName = "visits")
    TestdataLatestDepartureVehicle vehicle;

    @PreviousElementShadowVariable(sourceVariableName = "visits")
    TestdataLatestDepartureVisit previousVisit;

    int duration;

    // Independent of the vehicle's departure time, which depends on it.
    @ShadowVariable(supplierName = "cumulativeDurationSupplier")
    Integer cumulativeDuration;

    @ShadowVariable(supplierName = "endTimeSupplier")
    Integer endTime;

    public TestdataLatestDepartureVisit() {
    }

    public TestdataLatestDepartureVisit(String code, int duration) {
        super(code);
        this.duration = duration;
    }

    @ShadowSources({ "previousVisit", "previousVisit.cumulativeDuration" })
    public Integer cumulativeDurationSupplier() {
        if (previousVisit == null) {
            return duration;
        }
        return previousVisit.getCumulativeDuration() == null ? null : previousVisit.getCumulativeDuration() + duration;
    }

    @ShadowSources({ "vehicle", "vehicle.departureTime", "cumulativeDuration" })
    public Integer endTimeSupplier() {
        if (vehicle == null || vehicle.getDepartureTime() == null || cumulativeDuration == null) {
            return null;
        }
        return vehicle.getDepartureTime() + cumulativeDuration;
    }

    public int getDuration() {
        return duration;
    }

    public TestdataLatestDepartureVehicle getVehicle() {
        return vehicle;
    }

    public void setVehicle(TestdataLatestDepartureVehicle vehicle) {
        this.vehicle = vehicle;
    }

    public TestdataLatestDepartureVisit getPreviousVisit() {
        return previousVisit;
    }

    public void setPreviousVisit(TestdataLatestDepartureVisit previousVisit) {
        this.previousVisit = previousVisit;
    }

    public Integer getCumulativeDuration() {
        return cumulativeDuration;
    }

    public void setCumulativeDuration(Integer cumulativeDuration) {
        this.cumulativeDuration = cumulativeDuration;
    }

    public Integer getEndTime() {
        return endTime;
    }

    public void setEndTime(Integer endTime) {
        this.endTime = endTime;
    }
}
