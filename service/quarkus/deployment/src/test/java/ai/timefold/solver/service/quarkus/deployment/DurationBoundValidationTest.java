package ai.timefold.solver.service.quarkus.deployment;

import static ai.timefold.solver.service.quarkus.deployment.TimefoldModelDescriptorProcessor.DURATION_BOUND_EXTENSION;
import static ai.timefold.solver.service.quarkus.deployment.TimefoldModelDescriptorProcessor.validateDurationBoundExtensions;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.eclipse.microprofile.openapi.OASFactory;
import org.eclipse.microprofile.openapi.models.OpenAPI;
import org.eclipse.microprofile.openapi.models.media.Content;
import org.eclipse.microprofile.openapi.models.media.Schema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DurationBoundValidationTest {

    @ParameterizedTest
    @ValueSource(strings = { "nonNegative", "positive", "nonPositive", "negative" })
    void validDurationBoundValuesPass(String value) {
        OpenAPI openAPI = schemaWithDurationBound(value);
        assertThatCode(() -> validateDurationBoundExtensions(openAPI)).doesNotThrowAnyException();
    }

    @Test
    void invalidStringValueFails() {
        OpenAPI openAPI = schemaWithDurationBound("postive");
        assertThatThrownBy(() -> validateDurationBoundExtensions(openAPI))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(DURATION_BOUND_EXTENSION)
                .hasMessageContaining("postive")
                .hasMessageContaining("components.schemas.Visit.serviceDuration");
    }

    @Test
    void nonStringValueFails() {
        OpenAPI openAPI = schemaWithDurationBound(Boolean.TRUE);
        assertThatThrownBy(() -> validateDurationBoundExtensions(openAPI))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(DURATION_BOUND_EXTENSION)
                .hasMessageContaining("true");
    }

    @Test
    void cyclicSchemaDoesNotStackOverflow() {
        Schema node = OASFactory.createSchema();
        node.addExtension(DURATION_BOUND_EXTENSION, "nonNegative");
        node.addProperty("next", node);

        OpenAPI openAPI = OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().addSchema("Node", node));
        assertThatCode(() -> validateDurationBoundExtensions(openAPI)).doesNotThrowAnyException();
    }

    @Test
    void pathOperationSchemaIsValidated() {
        Schema paramSchema = OASFactory.createSchema();
        paramSchema.addExtension(DURATION_BOUND_EXTENSION, "bogus");

        OpenAPI openAPI = OASFactory.createOpenAPI()
                .paths(OASFactory.createPaths().addPathItem("/v1/items",
                        OASFactory.createPathItem().POST(OASFactory.createOperation()
                                .addParameter(OASFactory.createParameter().name("window").schema(paramSchema)))));

        assertThatThrownBy(() -> validateDurationBoundExtensions(openAPI))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("paths./v1/items.POST.parameters.window")
                .hasMessageContaining("bogus");
    }

    @Test
    void parameterContentSchemaIsValidated() {
        Schema paramSchema = OASFactory.createSchema();
        paramSchema.addExtension(DURATION_BOUND_EXTENSION, "bogus");
        Content content = OASFactory.createContent()
                .addMediaType("application/json", OASFactory.createMediaType().schema(paramSchema));

        OpenAPI openAPI = OASFactory.createOpenAPI()
                .paths(OASFactory.createPaths().addPathItem("/v1/items",
                        OASFactory.createPathItem().POST(OASFactory.createOperation()
                                .addParameter(OASFactory.createParameter().name("window").content(content)))));

        assertThatThrownBy(() -> validateDurationBoundExtensions(openAPI))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("paths./v1/items.POST.parameters.window.content.application/json")
                .hasMessageContaining("bogus");
    }

    @Test
    void componentParametersRequestBodiesResponsesAndHeadersAreValidated() {
        Schema invalidSchema = OASFactory.createSchema();
        invalidSchema.addExtension(DURATION_BOUND_EXTENSION, "bogus");
        Content jsonContent = OASFactory.createContent()
                .addMediaType("application/json", OASFactory.createMediaType().schema(invalidSchema));

        OpenAPI paramApi = OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().addParameter("Window",
                        OASFactory.createParameter().schema(invalidSchema)));
        assertThatThrownBy(() -> validateDurationBoundExtensions(paramApi))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("components.parameters.Window");

        OpenAPI requestBodyApi = OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().addRequestBody("SubmitBody",
                        OASFactory.createRequestBody().content(jsonContent)));
        assertThatThrownBy(() -> validateDurationBoundExtensions(requestBodyApi))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("components.requestBodies.SubmitBody.application/json");

        OpenAPI responseApi = OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().addResponse("ErrorResp",
                        OASFactory.createAPIResponse().content(jsonContent)));
        assertThatThrownBy(() -> validateDurationBoundExtensions(responseApi))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("components.responses.ErrorResp.application/json");

        OpenAPI headerApi = OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().addHeader("X-Window",
                        OASFactory.createHeader().schema(invalidSchema)));
        assertThatThrownBy(() -> validateDurationBoundExtensions(headerApi))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("components.headers.X-Window");

        OpenAPI opResponseHeaderApi = OASFactory.createOpenAPI()
                .paths(OASFactory.createPaths().addPathItem("/v1/items",
                        OASFactory.createPathItem().GET(OASFactory.createOperation()
                                .responses(OASFactory.createAPIResponses().addAPIResponse("200",
                                        OASFactory.createAPIResponse().addHeader("X-Duration",
                                                OASFactory.createHeader().schema(invalidSchema)))))));
        assertThatThrownBy(() -> validateDurationBoundExtensions(opResponseHeaderApi))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("paths./v1/items.GET.responses.200.headers.X-Duration");
    }

    private static OpenAPI schemaWithDurationBound(Object value) {
        Schema durationProperty = OASFactory.createSchema();
        durationProperty.addExtension(DURATION_BOUND_EXTENSION, value);

        Schema visitSchema = OASFactory.createSchema().addProperty("serviceDuration", durationProperty);
        return OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().addSchema("Visit", visitSchema));
    }
}
