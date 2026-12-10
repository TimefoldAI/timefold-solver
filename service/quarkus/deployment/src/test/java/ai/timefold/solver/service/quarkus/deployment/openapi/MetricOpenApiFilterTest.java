package ai.timefold.solver.service.quarkus.deployment.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import ai.timefold.solver.service.definition.api.metrics.DataFormat;
import ai.timefold.solver.service.definition.api.metrics.Metric;
import ai.timefold.solver.service.definition.api.metrics.ModelInputMetrics;
import ai.timefold.solver.service.quarkus.deployment.openapi.MetricMetadataResolver.MetricDefinition;

import org.eclipse.microprofile.openapi.OASFactory;
import org.eclipse.microprofile.openapi.models.OpenAPI;
import org.eclipse.microprofile.openapi.models.media.Schema;
import org.eclipse.microprofile.openapi.models.media.Schema.SchemaType;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.Index;
import org.jboss.jandex.Indexer;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonProperty;

class MetricOpenApiFilterTest {

    @Test
    void rejectsInvalidMinimum() {
        MetricDefinition invalid = new MetricDefinition("count", "count", "Count", "Count desc", "10",
                DataFormat.Values.NUMBER, "not-a-number", 1);
        MetricOpenApiFilter filter = new MetricOpenApiFilter(Map.of("Metrics", List.of(invalid)));

        Schema property = OASFactory.createSchema().type(List.of(SchemaType.INTEGER));
        Schema parent = OASFactory.createSchema().properties(Map.of("count", property));
        OpenAPI openAPI = OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().schemas(Map.of("Metrics", parent)));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> filter.filterOpenAPI(openAPI))
                .withMessageContaining("not-a-number")
                .withMessageContaining("count");
    }

    @Test
    void ignoresMissingComponentsSchemasAndProperties() {
        MetricDefinition metric = new MetricDefinition("count", "count", "Count", "Count desc", "10",
                DataFormat.Values.NUMBER, "0", 1);
        MetricOpenApiFilter filter = new MetricOpenApiFilter(Map.of("Metrics", List.of(metric)));

        OpenAPI emptyOpenApi = OASFactory.createOpenAPI();
        filter.filterOpenAPI(emptyOpenApi);
        assertThat(emptyOpenApi.getComponents()).isNull();

        OpenAPI missingSchemaOpenApi = OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().schemas(Map.of("Other", OASFactory.createSchema())));
        filter.filterOpenAPI(missingSchemaOpenApi);

        OpenAPI missingPropertyOpenApi = OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().schemas(
                        Map.of("Metrics", OASFactory.createSchema().properties(Map.of()))));
        filter.filterOpenAPI(missingPropertyOpenApi);
        assertThat(missingPropertyOpenApi.getComponents().getSchemas().get("Metrics").getProperties()).isEmpty();
    }

    @Test
    void parsesBooleanAndFallbackExamples() {
        MetricDefinition boolMetric = new MetricDefinition("flag", "flag", "Flag", "Flag desc", "true",
                DataFormat.Values.NUMBER, "", 1);
        MetricDefinition textNumberMetric = new MetricDefinition("badNum", "badNum", "BadNum", "BadNum desc", "N/A",
                DataFormat.Values.NUMBER, "", 2);
        MetricOpenApiFilter filter = new MetricOpenApiFilter(
                Map.of("Metrics", List.of(boolMetric, textNumberMetric)));

        Schema boolProp = OASFactory.createSchema().type(List.of(SchemaType.BOOLEAN));
        Schema numProp = OASFactory.createSchema().type(List.of(SchemaType.NUMBER));
        Schema parent = OASFactory.createSchema().properties(Map.of("flag", boolProp, "badNum", numProp));
        OpenAPI openAPI = OASFactory.createOpenAPI()
                .components(OASFactory.createComponents().schemas(Map.of("Metrics", parent)));

        filter.filterOpenAPI(openAPI);

        assertThat(boolProp.getExample()).isEqualTo(Boolean.TRUE);
        assertThat(boolProp.getMinimum()).isNull();
        assertThat(numProp.getExample()).isEqualTo("N/A");
    }

    @Test
    void resolvesJsonPropertyAndNullClassInfo() throws IOException {
        Indexer indexer = new Indexer();
        indexer.indexClass(RenamedMetricRecord.class);
        indexer.indexClass(Metric.class);
        Index index = indexer.complete();

        assertThat(MetricMetadataResolver.resolveMetrics(index, null)).isEmpty();

        ClassInfo classInfo = index.getClassByName(RenamedMetricRecord.class);
        assertThat(MetricMetadataResolver.resolveSchemaName(classInfo)).isEqualTo("RenamedMetrics");

        List<MetricDefinition> definitions = MetricMetadataResolver.resolveMetrics(index, classInfo);
        assertThat(definitions).containsExactly(
                new MetricDefinition("rawCount", "renamed_count", "Renamed count", "Renamed desc", "5",
                        DataFormat.Values.NUMBER, "0", 1));
    }

    @org.eclipse.microprofile.openapi.annotations.media.Schema(name = "RenamedMetrics")
    public record RenamedMetricRecord(
            @JsonProperty("renamed_count") @Metric(title = "Renamed count", example = "5",
                    description = "Renamed desc") int rawCount)
            implements
                ModelInputMetrics {
    }
}
