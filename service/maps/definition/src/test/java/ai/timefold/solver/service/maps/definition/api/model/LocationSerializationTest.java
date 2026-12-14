package ai.timefold.solver.service.maps.definition.api.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import jakarta.inject.Inject;

import ai.timefold.solver.service.maps.definition.impl.model.DefaultLocation;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class LocationSerializationTest {

    @Inject
    ObjectMapper objectMapper;

    @Test
    void serializeAsArray() throws JsonProcessingException {
        var location = Location.of(40.5044403760272, -76.37894009358867);

        var json = objectMapper.writeValueAsString(location);

        assertThat(json).isEqualTo("[40.5044403760272,-76.37894009358867]");
    }

    @Test
    void deserializeFromArray() throws JsonProcessingException {
        var location = objectMapper.readValue("[40.5044403760272,-76.37894009358867]", Location.class);

        assertThat(location).isInstanceOf(DefaultLocation.class);
        assertThat(location.getLatitude()).isEqualTo(40.5044403760272);
        assertThat(location.getLongitude()).isEqualTo(-76.37894009358867);
    }

    @Test
    void roundTripInsideContainer() throws JsonProcessingException {
        var original = List.of(Location.of(0, 0), Location.of(51.5074, -0.1278));

        var json = objectMapper.writeValueAsString(original);
        List<Location> deserialized = objectMapper.readValue(json, new TypeReference<>() {
        });

        assertThat(json).isEqualTo("[[0.0,0.0],[51.5074,-0.1278]]");
        assertThat(deserialized).containsExactlyElementsOf(original);
    }

}
