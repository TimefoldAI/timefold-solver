package ai.timefold.solver.core.testdomain.shadow.simple_list_fixed_loop;

import java.util.ArrayList;
import java.util.List;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.variable.PlanningListVariable;
import ai.timefold.solver.core.testdomain.TestdataObject;

@PlanningEntity
public class TestdataFixedLoopListEntity extends TestdataObject {

    @PlanningListVariable
    List<TestdataFixedLoopListValue> values;

    public TestdataFixedLoopListEntity() {
        this.values = new ArrayList<>();
    }

    public TestdataFixedLoopListEntity(String code) {
        super(code);
        this.values = new ArrayList<>();
    }

    public List<TestdataFixedLoopListValue> getValues() {
        return values;
    }

    public void setValues(List<TestdataFixedLoopListValue> values) {
        this.values = values;
    }
}
