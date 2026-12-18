package ai.timefold.solver.service.quarkus.deployment.openapi;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import ai.timefold.solver.service.quarkus.deployment.openapi.MetricMetadataResolver.MetricDefinition;

import org.eclipse.microprofile.openapi.OASFilter;
import org.eclipse.microprofile.openapi.models.OpenAPI;
import org.eclipse.microprofile.openapi.models.media.Schema;
import org.jspecify.annotations.NullMarked;

/**
 * Build-time {@link OASFilter} that expands {@code @Metric} annotations on
 * {@code ModelInputMetrics} and {@code ModelOutputMetrics} schemas into OpenAPI schema metadata.
 */
@NullMarked
public final class MetricOpenApiFilter implements OASFilter {

    public static final String X_TF_PRIORITY = "x-tf-priority";
    public static final String X_TF_EXAMPLE = "x-tf-example";

    private final Map<String, List<MetricDefinition>> metricsBySchemaName;

    public MetricOpenApiFilter(Map<String, List<MetricDefinition>> metricsBySchemaName) {
        this.metricsBySchemaName = Map.copyOf(Objects.requireNonNull(metricsBySchemaName, "metricsBySchemaName"));
    }

    @Override
    public void filterOpenAPI(OpenAPI openAPI) {
        if (openAPI.getComponents() == null || openAPI.getComponents().getSchemas() == null) {
            return;
        }
        Map<String, Schema> schemas = openAPI.getComponents().getSchemas();
        for (Map.Entry<String, List<MetricDefinition>> entry : metricsBySchemaName.entrySet()) {
            Schema metricClassSchema = schemas.get(entry.getKey());
            if (metricClassSchema == null || metricClassSchema.getProperties() == null) {
                continue;
            }
            Map<String, Schema> properties = metricClassSchema.getProperties();
            for (MetricDefinition metric : entry.getValue()) {
                Schema propertySchema = properties.get(metric.propertyName());
                if (propertySchema == null) {
                    continue;
                }
                applyMetricMetadata(propertySchema, metric);
            }
        }
    }

    private static void applyMetricMetadata(Schema propertySchema, MetricDefinition metric) {
        propertySchema.setTitle(metric.title());
        propertySchema.setDescription(metric.description());
        if (!metric.format().isEmpty()) {
            propertySchema.setFormat(metric.format());
        }
        propertySchema.setReadOnly(Boolean.TRUE);
        if (!metric.minimum().isEmpty()) {
            propertySchema.setMinimum(parseMinimum(metric));
        }
        propertySchema.setExample(parseExample(metric, propertySchema));
        propertySchema.addExtension(X_TF_PRIORITY, String.valueOf(metric.priority()));
        propertySchema.addExtension(X_TF_EXAMPLE, metric.example());
    }

    private static BigDecimal parseMinimum(MetricDefinition metric) {
        try {
            return new BigDecimal(metric.minimum());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "Invalid @Metric minimum (%s) on property (%s): must be a valid decimal number."
                            .formatted(metric.minimum(), metric.propertyName()),
                    e);
        }
    }

    private static Object parseExample(MetricDefinition metric, Schema propertySchema) {
        List<Schema.SchemaType> schemaTypes = propertySchema.getType();
        if (schemaTypes == null) {
            return metric.example();
        }
        if (schemaTypes.contains(Schema.SchemaType.INTEGER) || schemaTypes.contains(Schema.SchemaType.NUMBER)) {
            try {
                return new BigDecimal(metric.example());
            } catch (NumberFormatException ignored) {
                return metric.example();
            }
        }
        if (schemaTypes.contains(Schema.SchemaType.BOOLEAN)
                && ("true".equalsIgnoreCase(metric.example()) || "false".equalsIgnoreCase(metric.example()))) {
            return Boolean.valueOf(metric.example());
        }
        return metric.example();
    }
}
