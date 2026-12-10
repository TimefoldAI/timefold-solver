package ai.timefold.solver.service.json.internal.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.networknt.schema.JsonSchema;

class ValidatorTest {

    private static final String ISO_8601_OFFSET_DATE_TIME_SCHEMA = """
            {
              "description": "ISO 8601 datetime with offset to UTC)",
              "type": "string",
              "allOf":[
                {
                  "format":"date-time",
                  "type":"string"
                }
              ]
            }
            """;

    private JsonSchemaValidator validation;

    @BeforeEach
    void setup() {
        validation = new JsonSchemaValidator();
        validation.setup();
    }

    @Test
    void validOffsetDateTimeFormat() throws JsonProcessingException {
        JsonSchema schema = validation.readSchema(ISO_8601_OFFSET_DATE_TIME_SCHEMA);

        final String validOffsetDateTimeString = "2027-02-01T17:00:00Z";
        JsonNode payload = JsonNodeFactory.instance.textNode(validOffsetDateTimeString);

        List<String> errors = validation.validate(payload, schema);
        assertThat(errors).isEmpty();
    }

    @Test
    void invalidOffsetDateTimeFormat() throws JsonProcessingException {
        JsonSchema schema = validation.readSchema(ISO_8601_OFFSET_DATE_TIME_SCHEMA);

        final String invalidOffsetDateTimeString = "2027-02-01 17:00:00Z"; // ISO 8601 invalid (missing 'T' between date and time)
        JsonNode payload = JsonNodeFactory.instance.textNode(invalidOffsetDateTimeString);

        List<String> errors = validation.validate(payload, schema);
        assertThat(errors).hasSize(1).containsOnly(
                "$: does not match the date-time pattern must be a valid ISO-8601 date and time with an offset");
    }

    @Test
    void nonNegativeDuration() throws JsonProcessingException {
        JsonSchema schema = validation.readSchema("""
                {
                  "type": "string",
                  "format": "duration",
                  "x-nonNegativeDuration": true
                }
                """);

        assertThat(validation.validate(JsonNodeFactory.instance.textNode("PT1H"), schema)).isEmpty();
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("PT0S"), schema)).isEmpty();
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("P0D"), schema)).isEmpty();

        assertThat(validation.validate(JsonNodeFactory.instance.textNode("-PT1S"), schema))
                .containsOnly("$: must be a non-negative duration, got -PT1S");
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("PT-5M"), schema))
                .containsOnly("$: must be a non-negative duration, got PT-5M");
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("-P1D"), schema))
                .containsOnly("$: must be a non-negative duration, got -P1D");
    }

    @Test
    void nonNegativeDurationNullableAndDisabled() throws JsonProcessingException {
        JsonSchema nullableSchema = validation.readSchema("""
                {
                  "type": ["string", "null"],
                  "format": "duration",
                  "x-nonNegativeDuration": true
                }
                """);
        assertThat(validation.validate(JsonNodeFactory.instance.nullNode(), nullableSchema)).isEmpty();
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("-PT1S"), nullableSchema))
                .containsOnly("$: must be a non-negative duration, got -PT1S");

        JsonSchema disabledSchema = validation.readSchema("""
                {
                  "type": "string",
                  "format": "duration",
                  "x-nonNegativeDuration": false
                }
                """);
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("-PT1S"), disabledSchema)).isEmpty();

        JsonSchema stringFlagSchema = validation.readSchema("""
                {
                  "type": "string",
                  "x-nonNegativeDuration": "true"
                }
                """);
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("PT5M"), stringFlagSchema)).isEmpty();
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("-PT5M"), stringFlagSchema))
                .containsOnly("$: must be a non-negative duration, got -PT5M");
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("not-a-duration"), stringFlagSchema))
                .containsOnly("$: must be a valid ISO-8601 duration, got not-a-duration");
    }

    @Test
    void nonNegativeDurationWithAllOfObjectProperty() throws JsonProcessingException {
        JsonSchema schema = validation.readSchema("""
                {
                  "type": "object",
                  "properties": {
                    "serviceDuration": {
                      "type": "string",
                      "allOf": [
                        {
                          "format": "duration",
                          "type": "string"
                        }
                      ],
                      "x-nonNegativeDuration": true
                    }
                  }
                }
                """);
        var mapper = new ObjectMapper();
        assertThat(validation.validate(mapper.readTree("""
                {"serviceDuration": "PT0S"}
                """), schema)).isEmpty();
        assertThat(validation.validate(mapper.readTree("""
                {"serviceDuration": "-PT10S"}
                """), schema)).containsOnly("$.serviceDuration: must be a non-negative duration, got -PT10S");
    }

    @Test
    void positiveDuration() throws JsonProcessingException {
        JsonSchema schema = validation.readSchema("""
                {
                  "type": "string",
                  "format": "duration",
                  "x-positiveDuration": true
                }
                """);

        assertThat(validation.validate(JsonNodeFactory.instance.textNode("PT1S"), schema)).isEmpty();
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("PT0.001S"), schema)).isEmpty();
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("P1D"), schema)).isEmpty();

        assertThat(validation.validate(JsonNodeFactory.instance.textNode("PT0S"), schema))
                .containsOnly("$: must be a positive duration, got PT0S");
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("P0D"), schema))
                .containsOnly("$: must be a positive duration, got P0D");
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("-PT1S"), schema))
                .containsOnly("$: must be a positive duration, got -PT1S");
    }

    @Test
    void positiveDurationNullableAndDisabled() throws JsonProcessingException {
        JsonSchema nullableSchema = validation.readSchema("""
                {
                  "type": ["string", "null"],
                  "format": "duration",
                  "x-positiveDuration": true
                }
                """);
        assertThat(validation.validate(JsonNodeFactory.instance.nullNode(), nullableSchema)).isEmpty();
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("PT0S"), nullableSchema))
                .containsOnly("$: must be a positive duration, got PT0S");

        JsonSchema disabledSchema = validation.readSchema("""
                {
                  "type": "string",
                  "format": "duration",
                  "x-positiveDuration": false
                }
                """);
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("PT0S"), disabledSchema)).isEmpty();
        assertThat(validation.validate(JsonNodeFactory.instance.textNode("-PT1S"), disabledSchema)).isEmpty();
    }
}
