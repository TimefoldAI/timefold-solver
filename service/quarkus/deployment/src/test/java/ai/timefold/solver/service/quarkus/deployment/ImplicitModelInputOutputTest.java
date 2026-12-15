package ai.timefold.solver.service.quarkus.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.inject.Inject;

import ai.timefold.solver.service.definition.api.dto.dataset.ModelInput;
import ai.timefold.solver.service.definition.api.dto.dataset.ModelOutput;
import ai.timefold.solver.service.definition.api.dto.dataset.ModelRequest;
import ai.timefold.solver.service.quarkus.deployment.defaults.EmptyModelConfigOverrides;
import ai.timefold.solver.service.quarkus.deployment.testdata.implicitinputoutput.TestdataConstraintProvider;
import ai.timefold.solver.service.quarkus.deployment.testdata.implicitinputoutput.TestdataEntity;
import ai.timefold.solver.service.quarkus.deployment.testdata.implicitinputoutput.TestdataRest;
import ai.timefold.solver.service.quarkus.deployment.testdata.implicitinputoutput.TestdataSolution;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.test.QuarkusExtensionTest;

class ImplicitModelInputOutputTest {

    @RegisterExtension
    static final QuarkusExtensionTest config = ExtensionTestUtil.createDeploymentWithMandatoryConfig(TestdataEntity.class,
            TestdataSolution.class, TestdataConstraintProvider.class, TestdataRest.class);

    @Inject
    ObjectMapper objectMapper;

    @Test
    void solverModelImplementsModelInputAndModelOutput() {
        assertThat(TestdataSolution.class).isAssignableTo(ModelInput.class);
        assertThat(TestdataSolution.class).isAssignableTo(ModelOutput.class);
        assertThat(TestdataSolution.class.getGenericInterfaces())
                .hasSameSizeAs(TestdataSolution.class.getInterfaces())
                .contains(ModelInput.class, ModelOutput.class);
    }

    @Test
    void deserializeModelRequestWithSolverModelAsModelInput() throws JsonProcessingException {
        var requestType = objectMapper.getTypeFactory()
                .constructParametricType(ModelRequest.class, TestdataSolution.class, EmptyModelConfigOverrides.class);
        ModelRequest<?, ?> modelRequest = objectMapper.readValue("""
                {
                  "modelInput": {
                    "valueList": ["a", "b"],
                    "entityList": [{}, {}]
                  }
                }
                """, requestType);

        assertThat(modelRequest.modelInput())
                .isInstanceOfSatisfying(TestdataSolution.class, solution -> {
                    assertThat(solution.getValueList()).containsExactly("a", "b");
                    assertThat(solution.getEntityList()).hasSize(2);
                });
    }
}
