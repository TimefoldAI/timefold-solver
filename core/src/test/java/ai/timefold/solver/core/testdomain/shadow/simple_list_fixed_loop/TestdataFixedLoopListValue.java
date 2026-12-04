package ai.timefold.solver.core.testdomain.shadow.simple_list_fixed_loop;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.variable.PreviousElementShadowVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.testdomain.TestdataObject;

/**
 * Its variables a and b read each other, a fixed loop on every value.
 */
@PlanningEntity
public class TestdataFixedLoopListValue extends TestdataObject {

    @PreviousElementShadowVariable(sourceVariableName = "values")
    TestdataFixedLoopListValue previous;

    @ShadowVariable(supplierName = "aSupplier")
    Integer a;

    @ShadowVariable(supplierName = "bSupplier")
    Integer b;

    public TestdataFixedLoopListValue() {
    }

    public TestdataFixedLoopListValue(String code) {
        super(code);
    }

    public TestdataFixedLoopListValue getPrevious() {
        return previous;
    }

    public void setPrevious(TestdataFixedLoopListValue previous) {
        this.previous = previous;
    }

    public Integer getA() {
        return a;
    }

    public void setA(Integer a) {
        this.a = a;
    }

    public Integer getB() {
        return b;
    }

    public void setB(Integer b) {
        this.b = b;
    }

    @ShadowSources({ "previous.a", "b" })
    public Integer aSupplier() {
        return b;
    }

    @ShadowSources("a")
    public Integer bSupplier() {
        return a;
    }
}
