package ai.timefold.solver.service.maps.service.client.impl;

import ai.timefold.solver.service.maps.definition.internal.MapManagementApi;
import ai.timefold.solver.service.maps.definition.internal.MapServiceApi;
import ai.timefold.solver.service.maps.definition.internal.MapServiceHealthCheckApi;
import ai.timefold.solver.service.maps.service.client.impl.error.MapServiceExceptionMapper;

import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.annotation.RegisterProvider;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@RegisterRestClient(configKey = "map-service")
@RegisterProvider(MapServiceExceptionMapper.class)
@RegisterClientHeaders(ServiceAccountTokenHeadersFactory.class)
public interface MapServiceClient extends MapServiceApi, MapServiceHealthCheckApi, MapManagementApi {

}
