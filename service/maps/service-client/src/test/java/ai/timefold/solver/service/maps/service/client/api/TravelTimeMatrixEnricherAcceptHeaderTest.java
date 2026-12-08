package ai.timefold.solver.service.maps.service.client.api;

import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import java.net.URI;
import java.util.List;

import jakarta.inject.Inject;

import ai.timefold.solver.service.maps.api.model.Location;
import ai.timefold.solver.service.maps.service.client.util.RemoteMapServiceConfigurationProfile;
import ai.timefold.solver.service.maps.service.client.util.SampleModel;
import ai.timefold.solver.service.maps.service.integration.internal.MapServiceApi;
import ai.timefold.solver.service.maps.service.test.api.MapServiceApiWiremockExtensions;

import org.assertj.core.api.Assertions;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusTest
@QuarkusTestResource(MapServiceApiWiremockExtensions.class)
@TestProfile(RemoteMapServiceConfigurationProfile.class)
class TravelTimeMatrixEnricherAcceptHeaderTest {

    @Inject
    TravelTimeMatrixEnricher enricher;

    @ConfigProperty(name = "timefold.platform.map-service.url")
    URI mapServiceUrl;

    @Test
    void distanceRequestsAcceptFlatbuffersAndJson() {
        SampleModel sampleModel =
                new SampleModel("accept-header", List.of(new Location(0, 0), new Location(1, 1)));

        enricher.enrich(sampleModel);
        enricher.enrich(sampleModel);

        WireMock mapService = new WireMock(mapServiceUrl.getHost(), mapServiceUrl.getPort());
        List<LoggedRequest> matrixRequests = mapService.find(postRequestedFor(urlPathEqualTo("/v1/distances")));
        List<LoggedRequest> updateRequests = mapService.find(getRequestedFor(urlPathEqualTo("/v1/distances")));
        Assertions.assertThat(matrixRequests).isNotEmpty();
        Assertions.assertThat(updateRequests).isNotEmpty();
        Assertions.assertThat(matrixRequests).allSatisfy(TravelTimeMatrixEnricherAcceptHeaderTest::assertAcceptsBothFormats);
        Assertions.assertThat(updateRequests).allSatisfy(TravelTimeMatrixEnricherAcceptHeaderTest::assertAcceptsBothFormats);
    }

    private static void assertAcceptsBothFormats(LoggedRequest request) {
        Assertions.assertThat(request.getHeader("Accept"))
                .contains(MapServiceApi.APPLICATION_FLATBUFFERS)
                .contains("application/json");
    }
}
