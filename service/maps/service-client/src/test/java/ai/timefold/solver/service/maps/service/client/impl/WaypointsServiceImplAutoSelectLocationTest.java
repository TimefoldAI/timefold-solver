package ai.timefold.solver.service.maps.service.client.impl;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.inject.Inject;

import ai.timefold.solver.service.definition.api.dto.dataset.Metadata;
import ai.timefold.solver.service.definition.impl.enrichment.MapEnrichmentContext;
import ai.timefold.solver.service.definition.internal.events.InitSolutionEvent;
import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.service.client.util.MapServiceInvocationCounter;
import ai.timefold.solver.service.maps.service.client.util.RemoteMapServiceConfigurationProfile;
import ai.timefold.solver.service.maps.service.client.util.SampleModel;
import ai.timefold.solver.service.maps.service.test.preview.api.MapServiceApiWiremockExtensions;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusTest
@QuarkusTestResource(MapServiceApiWiremockExtensions.class)
@TestProfile(WaypointsServiceImplAutoSelectLocationTest.AutoSelectLocationProfile.class)
class WaypointsServiceImplAutoSelectLocationTest {

    @Inject
    WaypointsServiceImpl waypointsService;

    @Inject
    MapEnrichmentContext mapEnrichmentContext;

    @Inject
    MapServiceInvocationCounter mapServiceInvocationCounter;

    @BeforeEach
    void prepare() {
        mapServiceInvocationCounter.resetWaypointsInvocationCounter();
    }

    @AfterEach
    void cleanUp() {
        mapEnrichmentContext.setResolvedMapLocation(null);
    }

    @Test
    void waypointsUseResolvedLocation() {
        mapEnrichmentContext.setResolvedMapLocation("us-georgia");

        requestWaypoints();

        assertThat(mapServiceInvocationCounter.getLastWaypointsOptions())
                .contains("location:us-georgia")
                .doesNotContain("auto-select");
    }

    @Test
    void waypointsUseAutoSelectWithoutResolvedLocation() {
        requestWaypoints();

        assertThat(mapServiceInvocationCounter.getLastWaypointsOptions()).contains("location:auto-select");
    }

    private void requestWaypoints() {
        var metadata = new Metadata<>();
        var model = new SampleModel(List.of(Location.of(0, 0), Location.of(1, 1)));
        waypointsService.onInitSolution(new InitSolutionEvent(metadata, model, null, null, null, null));
        waypointsService.getWaypoints(metadata.getId(), Set.of());
        assertThat(mapServiceInvocationCounter.getWaypointsInvocationCounter()).isEqualTo(1);
    }

    public static class AutoSelectLocationProfile extends RemoteMapServiceConfigurationProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            Map<String, String> overrides = new HashMap<>(super.getConfigOverrides());
            overrides.put("timefold.platform.map-service.location", "auto-select");
            return overrides;
        }
    }
}
