package ai.timefold.solver.core.testdomain.shadow.mixed_list_chain;

import java.util.ArrayList;
import java.util.List;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.variable.PlanningListVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.testdomain.TestdataObject;

@PlanningEntity
public class TestdataMixedListChainVehicle extends TestdataObject {

    @PlanningListVariable(allowsUnassignedValues = true)
    List<TestdataMixedListChainVisit> visits = new ArrayList<>();

    @ShadowVariable(supplierName = "endTimeSupplier")
    Integer endTime;

    public TestdataMixedListChainVehicle() {
    }

    public TestdataMixedListChainVehicle(String code) {
        super(code);
    }

    @ShadowSources("visits[].endTime")
    public Integer endTimeSupplier() {
        return visits.isEmpty() ? 0 : visits.getLast().getEndTime();
    }

    public List<TestdataMixedListChainVisit> getVisits() {
        return visits;
    }

    public void setVisits(List<TestdataMixedListChainVisit> visits) {
        this.visits = visits;
    }

    public Integer getEndTime() {
        return endTime;
    }

    public void setEndTime(Integer endTime) {
        this.endTime = endTime;
    }
}
