package ai.timefold.solver.core.testdomain.shadow.multi_entity_chain_dynamic;

import java.util.ArrayList;
import java.util.List;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.variable.PlanningListVariable;
import ai.timefold.solver.core.api.domain.variable.PlanningVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.testdomain.TestdataObject;

/**
 * Unlike {@code TestdataMultiEntityChainVehicle}, the vehicle it starts after is a planning variable,
 * so the edge from that vehicle's end time to this vehicle's departure time changes while solving.
 */
@PlanningEntity
public class TestdataDynamicMultiEntityChainVehicle extends TestdataObject {

    @PlanningVariable(allowsUnassigned = true)
    TestdataDynamicMultiEntityChainVehicle previousVehicle;

    @PlanningListVariable(allowsUnassignedValues = true)
    List<TestdataDynamicMultiEntityChainVisit> visits = new ArrayList<>();

    @ShadowVariable(supplierName = "departureTimeSupplier")
    Integer departureTime;

    @ShadowVariable(supplierName = "endTimeSupplier")
    Integer endTime;

    public TestdataDynamicMultiEntityChainVehicle() {
    }

    public TestdataDynamicMultiEntityChainVehicle(String code) {
        super(code);
    }

    @ShadowSources({ "previousVehicle", "previousVehicle.endTime" })
    public Integer departureTimeSupplier() {
        return previousVehicle == null ? 0 : previousVehicle.getEndTime();
    }

    @ShadowSources({ "visits[].endTime", "departureTime" })
    public Integer endTimeSupplier() {
        return visits.isEmpty() ? departureTime : visits.getLast().getEndTime();
    }

    public TestdataDynamicMultiEntityChainVehicle getPreviousVehicle() {
        return previousVehicle;
    }

    public void setPreviousVehicle(TestdataDynamicMultiEntityChainVehicle previousVehicle) {
        this.previousVehicle = previousVehicle;
    }

    public List<TestdataDynamicMultiEntityChainVisit> getVisits() {
        return visits;
    }

    public void setVisits(List<TestdataDynamicMultiEntityChainVisit> visits) {
        this.visits = visits;
    }

    public Integer getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(Integer departureTime) {
        this.departureTime = departureTime;
    }

    public Integer getEndTime() {
        return endTime;
    }

    public void setEndTime(Integer endTime) {
        this.endTime = endTime;
    }
}
