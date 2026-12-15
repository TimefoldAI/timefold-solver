package ai.timefold.solver.service.quarkus.deployment;

import ai.timefold.solver.service.quarkus.deployment.testdata.defaultconfigprofile.TestdataConstraintProvider;
import ai.timefold.solver.service.quarkus.deployment.testdata.defaultconfigprofile.TestdataEntity;
import ai.timefold.solver.service.quarkus.deployment.testdata.defaultconfigprofile.TestdataRest;
import ai.timefold.solver.service.quarkus.deployment.testdata.defaultconfigprofile.TestdataSolution;
import ai.timefold.solver.service.quarkus.deployment.testdata.durationbound.TestdataInvalidDurationBoundConfigOverrides;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

class DurationBoundValidationBuildTest {

    @RegisterExtension
    static final QuarkusExtensionTest config =
            ExtensionTestUtil.createDeploymentWithMandatoryConfig(TestdataInvalidDurationBoundConfigOverrides.class,
                    TestdataEntity.class, TestdataSolution.class, TestdataConstraintProvider.class, TestdataRest.class)
                    .assertException(throwable -> {
                        Assertions.assertThat(throwable).isInstanceOf(IllegalStateException.class);
                        Assertions.assertThat(throwable.getMessage())
                                .contains("x-durationBound")
                                .contains("invalid");
                    });

    @Test
    void invalidDurationBoundFailsBuild() {
        Assertions.fail("The test app is supposed to fail fast at build time.");
    }
}
