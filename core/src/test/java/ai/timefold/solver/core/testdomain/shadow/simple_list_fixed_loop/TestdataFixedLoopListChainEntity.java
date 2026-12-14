package ai.timefold.solver.core.testdomain.shadow.simple_list_fixed_loop;

import java.util.ArrayList;
import java.util.List;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.variable.PlanningListVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.testdomain.TestdataObject;

/**
 * Unlike {@link TestdataFixedLoopListEntity}, it has a declarative shadow variable of its own,
 * so its values are represented by a chain node.
 */
@PlanningEntity
public class TestdataFixedLoopListChainEntity extends TestdataObject {

    @PlanningListVariable
    List<TestdataFixedLoopListValue> values;

    @ShadowVariable(supplierName = "lastASupplier")
    Integer lastA;

    public TestdataFixedLoopListChainEntity() {
        this.values = new ArrayList<>();
    }

    public TestdataFixedLoopListChainEntity(String code) {
        super(code);
        this.values = new ArrayList<>();
    }

    public List<TestdataFixedLoopListValue> getValues() {
        return values;
    }

    public void setValues(List<TestdataFixedLoopListValue> values) {
        this.values = values;
    }

    public Integer getLastA() {
        return lastA;
    }

    public void setLastA(Integer lastA) {
        this.lastA = lastA;
    }

    @ShadowSources("values[].a")
    public Integer lastASupplier() {
        return values.isEmpty() ? null : values.getLast().getA();
    }
}
