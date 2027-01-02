package ai.timefold.solver.service.maps.service.client.impl;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import ai.timefold.solver.service.definition.internal.platform.PodPoolClaimed;
import ai.timefold.solver.service.maps.definition.api.model.TransportType;

import org.junit.jupiter.api.Test;

class MapServiceOptionsSupplierTest {

    @Test
    void noConfigurationDefaultsToCar() {
        assertThat(supplier(null, null).getOptions()).isEqualTo("transportType:car");
        assertThat(supplier(null, null).options().build()).isEqualTo("transportType:car");
    }

    @Test
    void defaultTransportTypeComesFromConfiguration() {
        assertThat(supplier("bicycle", null).options().build()).contains("bicycle");
        assertThat(supplier("bicycle", null).getOptions()).contains("bicycle");
    }

    @Test
    void autoSelectResolvesToTheDefaultTransportType() {
        // car is allowed, and therefore the default
        assertThat(supplier("auto-select", "bicycle,car").options().build()).contains("car");
        // car is not allowed, so the first allowed one is the default
        assertThat(supplier("auto-select", "bicycle,foot").options().build()).contains("bicycle");
    }

    @Test
    void overridesTakePrecedenceOverConfiguration() {
        assertThat(supplier("bicycle", null).options().transportType(TransportType.FOOT).build())
                .contains("foot")
                .doesNotContain("bicycle");
    }

    @Test
    void autoSelectOrNullTransportTypeOmitsTheOption() {
        assertThat(supplier("bicycle", null).options().transportType(TransportType.AUTO_SELECT).build())
                .doesNotContain("bicycle")
                .doesNotContain("auto-select");
        assertThat(supplier("bicycle", null).options().transportType(null).build()).doesNotContain("bicycle");
    }

    @Test
    void locationSetNameIsOnlyAddedWhenSet() {
        var supplier = supplier(null, null);
        assertThat(supplier.options().build()).doesNotContain("my-set");
        assertThat(supplier.options().locationSetName("my-set").build()).contains("my-set");
        assertThat(supplier.options().locationSetName("my-set").locationSetName(null).build()).doesNotContain("my-set");
    }

    @Test
    void podPoolClaimReadsTheOptionsAgain() {
        var supplier = supplier(null, null);
        assertThat(supplier.getOptions()).doesNotContain("tenant-1");
        assertThat(supplier.isUseTraffic()).isFalse();

        System.setProperty(MapServiceOptionsSupplier.TENANT_ID_PROPERTY, "tenant-1");
        System.setProperty(MapServiceOptionsSupplier.ORGANIZATION_ID_PROPERTY, "organization-1");
        System.setProperty(MapServiceOptionsSupplier.TRANSPORT_TYPE_PROPERTY, "bicycle");
        System.setProperty(MapServiceOptionsSupplier.USE_TRAFFIC_PROPERTY, "true");
        try {
            supplier.onPodPoolClaimed(new PodPoolClaimed());
        } finally {
            System.clearProperty(MapServiceOptionsSupplier.TENANT_ID_PROPERTY);
            System.clearProperty(MapServiceOptionsSupplier.ORGANIZATION_ID_PROPERTY);
            System.clearProperty(MapServiceOptionsSupplier.TRANSPORT_TYPE_PROPERTY);
            System.clearProperty(MapServiceOptionsSupplier.USE_TRAFFIC_PROPERTY);
        }

        assertThat(supplier.getOptions()).contains("tenantId:tenant-1").contains("organizationId:organization-1")
                .contains("bicycle");
        assertThat(supplier.isUseTraffic()).isTrue();
    }

    @Test
    void tenantAndOrganizationAreAddedWhenConfigured() {
        assertThat(supplierFor(Optional.of("a-tenant"), Optional.of("an-organization")).getOptions())
                .isEqualTo("tenantId:a-tenant,organizationId:an-organization,transportType:car");
        assertThat(supplierFor(Optional.of("a-tenant"), Optional.empty()).getOptions())
                .isEqualTo("tenantId:a-tenant,transportType:car");
    }

    @Test
    void resolvedLocationReplacesAutoSelectLocation() {
        assertThat(supplierWithLocation("auto-select").options().resolvedLocation("us-georgia").build())
                .contains("location:us-georgia")
                .doesNotContain("auto-select");
        assertThat(supplierWithLocation("AUTO-SELECT").options().resolvedLocation("us-georgia").build())
                .contains("location:us-georgia");
    }

    @Test
    void resolvedLocationDoesNotReplaceExplicitLocation() {
        assertThat(supplierWithLocation("belgium").options().resolvedLocation("us-georgia").build())
                .contains("location:belgium")
                .doesNotContain("us-georgia");
    }

    @Test
    void missingResolvedLocationKeepsAutoSelectLocation() {
        assertThat(supplierWithLocation("auto-select").options().resolvedLocation(null).build())
                .contains("location:auto-select");
        assertThat(supplierWithLocation("auto-select").options().resolvedLocation("").build())
                .contains("location:auto-select");
        assertThat(supplierWithLocation("auto-select").options().build())
                .contains("location:auto-select");
    }

    @Test
    void resolvedLocationIsIgnoredWithoutConfiguredLocation() {
        assertThat(supplier(null, null).options().resolvedLocation("us-georgia").build())
                .doesNotContain("us-georgia");
    }

    private static MapServiceOptionsSupplier supplierWithLocation(String location) {
        return new MapServiceOptionsSupplier(Optional.empty(), Optional.of(location), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    private static MapServiceOptionsSupplier supplier(String transportType, String allowedTransportTypes) {
        return new MapServiceOptionsSupplier(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.ofNullable(transportType),
                Optional.ofNullable(allowedTransportTypes));
    }

    private static MapServiceOptionsSupplier supplierFor(Optional<String> tenantId, Optional<String> organizationId) {
        return new MapServiceOptionsSupplier(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), tenantId, organizationId, Optional.empty(), Optional.empty(),
                Optional.empty());
    }
}
