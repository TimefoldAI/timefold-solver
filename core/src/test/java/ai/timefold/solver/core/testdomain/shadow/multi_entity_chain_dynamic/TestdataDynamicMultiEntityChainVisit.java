package ai.timefold.solver.core.testdomain.shadow.multi_entity_chain_dynamic;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.variable.InverseRelationShadowVariable;
import ai.timefold.solver.core.api.domain.variable.PreviousElementShadowVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.testdomain.TestdataObject;

@PlanningEntity
public class TestdataDynamicMultiEntityChainVisit extends TestdataObject {

    @InverseRelationShadowVariable(sourceVariableName = "visits")
    TestdataDynamicMultiEntityChainVehicle vehicle;

    @PreviousElementShadowVariable(sourceVariableName = "visits")
    TestdataDynamicMultiEntityChainVisit previousVisit;

    int duration;

    @ShadowVariable(supplierName = "endTimeSupplier")
    Integer endTime;

    public TestdataDynamicMultiEntityChainVisit() {
    }

    public TestdataDynamicMultiEntityChainVisit(String code, int duration) {
        super(code);
        this.duration = duration;
    }

    @ShadowSources({ "vehicle", "vehicle.departureTime", "previousVisit", "previousVisit.endTime" })
    public Integer endTimeSupplier() {
        if (vehicle == null) {
            return null;
        }
        var startTime = previousVisit == null ? vehicle.getDepartureTime() : previousVisit.getEndTime();
        return startTime == null ? null : startTime + duration;
    }

    public TestdataDynamicMultiEntityChainVehicle getVehicle() {
        return vehicle;
    }

    public void setVehicle(TestdataDynamicMultiEntityChainVehicle vehicle) {
        this.vehicle = vehicle;
    }

    public TestdataDynamicMultiEntityChainVisit getPreviousVisit() {
        return previousVisit;
    }

    public void setPreviousVisit(TestdataDynamicMultiEntityChainVisit previousVisit) {
        this.previousVisit = previousVisit;
    }

    public Integer getEndTime() {
        return endTime;
    }

    public void setEndTime(Integer endTime) {
        this.endTime = endTime;
    }
}
