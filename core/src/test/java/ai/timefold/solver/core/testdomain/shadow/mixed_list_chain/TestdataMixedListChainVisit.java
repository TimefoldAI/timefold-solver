package ai.timefold.solver.core.testdomain.shadow.mixed_list_chain;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.variable.InverseRelationShadowVariable;
import ai.timefold.solver.core.api.domain.variable.PlanningVariable;
import ai.timefold.solver.core.api.domain.variable.PreviousElementShadowVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.testdomain.TestdataObject;

/**
 * A list element with a basic planning variable of its own, the delay before the next visit starts,
 * read by the next visit's start time and by its own {@link #delayed}.
 */
@PlanningEntity
public class TestdataMixedListChainVisit extends TestdataObject {

    @PlanningVariable
    Integer delay;

    @InverseRelationShadowVariable(sourceVariableName = "visits")
    TestdataMixedListChainVehicle vehicle;

    @PreviousElementShadowVariable(sourceVariableName = "visits")
    TestdataMixedListChainVisit previousVisit;

    int duration;

    @ShadowVariable(supplierName = "startTimeSupplier")
    Integer startTime;

    @ShadowVariable(supplierName = "endTimeSupplier")
    Integer endTime;

    // Unchanged when the delay changes from one positive value to another,
    // while the next visit's start time changes.
    @ShadowVariable(supplierName = "delayedSupplier")
    Boolean delayed;

    public TestdataMixedListChainVisit() {
    }

    public TestdataMixedListChainVisit(String code, int duration, int delay) {
        super(code);
        this.duration = duration;
        this.delay = delay;
    }

    @ShadowSources({ "vehicle", "previousVisit", "previousVisit.endTime", "previousVisit.delay" })
    public Integer startTimeSupplier() {
        if (vehicle == null) {
            return null;
        }
        if (previousVisit == null) {
            return 0;
        }
        if (previousVisit.getEndTime() == null || previousVisit.getDelay() == null) {
            return null;
        }
        return previousVisit.getEndTime() + previousVisit.getDelay();
    }

    @ShadowSources("startTime")
    public Integer endTimeSupplier() {
        return startTime == null ? null : startTime + duration;
    }

    @ShadowSources("delay")
    public Boolean delayedSupplier() {
        return delay == null ? null : delay > 0;
    }

    public Integer getDelay() {
        return delay;
    }

    public void setDelay(Integer delay) {
        this.delay = delay;
    }

    public TestdataMixedListChainVehicle getVehicle() {
        return vehicle;
    }

    public void setVehicle(TestdataMixedListChainVehicle vehicle) {
        this.vehicle = vehicle;
    }

    public TestdataMixedListChainVisit getPreviousVisit() {
        return previousVisit;
    }

    public void setPreviousVisit(TestdataMixedListChainVisit previousVisit) {
        this.previousVisit = previousVisit;
    }

    public Integer getStartTime() {
        return startTime;
    }

    public void setStartTime(Integer startTime) {
        this.startTime = startTime;
    }

    public Integer getEndTime() {
        return endTime;
    }

    public void setEndTime(Integer endTime) {
        this.endTime = endTime;
    }

    public Boolean getDelayed() {
        return delayed;
    }

    public void setDelayed(Boolean delayed) {
        this.delayed = delayed;
    }
}
