package ai.timefold.solver.service.quarkus.deployment.openapi;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import ai.timefold.solver.service.definition.api.metrics.DataFormat;
import ai.timefold.solver.service.definition.api.metrics.Metric;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.AnnotationValue;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.RecordComponentInfo;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Resolves {@link Metric} metadata from Jandex {@link ClassInfo} declarations at build time.
 */
@NullMarked
public final class MetricMetadataResolver {

    public static final DotName METRIC_ANNOTATION = DotName.createSimple(Metric.class.getName());
    private static final DotName SCHEMA_ANNOTATION =
            DotName.createSimple("org.eclipse.microprofile.openapi.annotations.media.Schema");
    private static final DotName JSON_PROPERTY_ANNOTATION = DotName.createSimple(JsonProperty.class.getName());

    private MetricMetadataResolver() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Resolved metadata for a single {@link Metric}-annotated member.
     *
     * @param memberName original Java field, record component, or method name
     * @param propertyName OpenAPI / JSON property name
     * @param title metric display title
     * @param description metric description
     * @param example metric example value
     * @param format metric format (one of {@link DataFormat.Values})
     * @param minimum minimum constraint string, or {@code ""} if omitted
     * @param priority resolved 1-based priority
     */
    public record MetricDefinition(
            String memberName,
            String propertyName,
            String title,
            String description,
            String example,
            String format,
            String minimum,
            int priority) {
    }

    /**
     * Resolves the OpenAPI component schema name for the given metrics class.
     *
     * @param classInfo the metrics class
     * @return the schema name used in OpenAPI {@code components/schemas}
     */
    public static String resolveSchemaName(ClassInfo classInfo) {
        AnnotationInstance schemaAnnotation = classInfo.declaredAnnotation(SCHEMA_ANNOTATION);
        if (schemaAnnotation != null) {
            String explicitName = stringAttribute(schemaAnnotation, "name", "");
            if (!explicitName.isEmpty()) {
                return explicitName;
            }
        }
        return classInfo.name().withoutPackagePrefix();
    }

    /**
     * Resolves all {@link Metric}-annotated members of {@code classInfo} in declaration order.
     *
     * @param index the Jandex index
     * @param classInfo the metrics class, or {@code null}
     * @return resolved metric definitions in declaration order
     */
    public static List<MetricDefinition> resolveMetrics(IndexView index, @Nullable ClassInfo classInfo) {
        if (classInfo == null) {
            return List.of();
        }
        if (classInfo.isRecord()) {
            return resolveRecordMetrics(classInfo);
        }
        return resolveClassMetrics(index, classInfo);
    }

    private static List<MetricDefinition> resolveRecordMetrics(ClassInfo classInfo) {
        List<MetricDefinition> metrics = new ArrayList<>();
        List<RecordComponentInfo> components = classInfo.recordComponentsInDeclarationOrder();
        for (int i = 0; i < components.size(); i++) {
            RecordComponentInfo component = components.get(i);
            FieldInfo field = classInfo.field(component.name());
            MethodInfo accessor = classInfo.method(component.name());
            AnnotationInstance metricAnnotation = firstNonNull(
                    targetAnnotation(component, METRIC_ANNOTATION),
                    targetAnnotation(field, METRIC_ANNOTATION),
                    targetAnnotation(accessor, METRIC_ANNOTATION));
            if (metricAnnotation == null) {
                continue;
            }
            String propertyName = resolvePropertyName(component.name(), component, field, accessor);
            metrics.add(toMetricDefinition(component.name(), propertyName, metricAnnotation, i + 1));
        }
        return metrics;
    }

    private static List<MetricDefinition> resolveClassMetrics(IndexView index, ClassInfo classInfo) {
        List<MetricDefinition> metrics = new ArrayList<>();
        Set<String> seenPropertyNames = new HashSet<>();
        int declarationIndex = 1;

        ClassInfo current = classInfo;
        while (current != null && !DotName.OBJECT_NAME.equals(current.name())) {
            for (FieldInfo field : current.fieldsInDeclarationOrder()) {
                if (Modifier.isStatic(field.flags()) || field.isSynthetic()) {
                    continue;
                }
                MethodInfo getter = findGetter(current, field.name());
                AnnotationInstance metricAnnotation = firstNonNull(
                        targetAnnotation(field, METRIC_ANNOTATION),
                        targetAnnotation(getter, METRIC_ANNOTATION));
                if (metricAnnotation != null) {
                    String propertyName = resolvePropertyName(field.name(), field, getter);
                    if (seenPropertyNames.add(propertyName)) {
                        metrics.add(toMetricDefinition(field.name(), propertyName, metricAnnotation, declarationIndex));
                    }
                } else {
                    seenPropertyNames.add(resolvePropertyName(field.name(), field, getter));
                }
                declarationIndex++;
            }

            for (MethodInfo method : current.methodsInDeclarationOrder()) {
                if (Modifier.isStatic(method.flags()) || method.isSynthetic() || !method.parameters().isEmpty()) {
                    continue;
                }
                AnnotationInstance metricAnnotation = targetAnnotation(method, METRIC_ANNOTATION);
                if (metricAnnotation == null) {
                    continue;
                }
                String defaultName = getterPropertyName(method.name());
                String propertyName = resolvePropertyName(defaultName, method);
                if (seenPropertyNames.add(propertyName)) {
                    metrics.add(toMetricDefinition(method.name(), propertyName, metricAnnotation, declarationIndex));
                    declarationIndex++;
                }
            }

            DotName superName = current.superName();
            current = superName != null && !DotName.OBJECT_NAME.equals(superName) ? index.getClassByName(superName) : null;
        }
        return metrics;
    }

    private static MetricDefinition toMetricDefinition(String memberName, String propertyName,
            AnnotationInstance metricAnnotation, int defaultPriority) {
        String title = stringAttribute(metricAnnotation, "title", propertyName);
        String description = stringAttribute(metricAnnotation, "description", "");
        String example = stringAttribute(metricAnnotation, "example", "");
        String format = stringAttribute(metricAnnotation, "format", DataFormat.Values.NUMBER);
        String minimum = stringAttribute(metricAnnotation, "minimum", "0");
        int explicitPriority = intAttribute(metricAnnotation, "priority", -1);
        int priority = explicitPriority == -1 ? defaultPriority : explicitPriority;
        return new MetricDefinition(memberName, propertyName, title, description, example, format, minimum, priority);
    }

    private static String resolvePropertyName(String defaultName, @Nullable AnnotationTarget... targets) {
        for (AnnotationTarget target : targets) {
            AnnotationInstance schema = targetAnnotation(target, SCHEMA_ANNOTATION);
            if (schema != null) {
                String schemaName = stringAttribute(schema, "name", "");
                if (!schemaName.isEmpty()) {
                    return schemaName;
                }
            }
        }
        for (AnnotationTarget target : targets) {
            AnnotationInstance jsonProperty = targetAnnotation(target, JSON_PROPERTY_ANNOTATION);
            if (jsonProperty != null) {
                String jsonName = stringAttribute(jsonProperty, "value", "");
                if (!jsonName.isEmpty()) {
                    return jsonName;
                }
            }
        }
        return defaultName;
    }

    private static @Nullable MethodInfo findGetter(ClassInfo classInfo, String fieldName) {
        String capitalized = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
        MethodInfo getter = classInfo.method("get" + capitalized);
        if (getter != null) {
            return getter;
        }
        return classInfo.method("is" + capitalized);
    }

    private static String getterPropertyName(String methodName) {
        if (methodName.startsWith("get") && methodName.length() > 3) {
            return decapitalize(methodName.substring(3));
        }
        if (methodName.startsWith("is") && methodName.length() > 2) {
            return decapitalize(methodName.substring(2));
        }
        return methodName;
    }

    private static String decapitalize(String name) {
        if (name.length() > 1 && Character.isUpperCase(name.charAt(0)) && Character.isUpperCase(name.charAt(1))) {
            return name;
        }
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    private static @Nullable AnnotationInstance targetAnnotation(@Nullable AnnotationTarget target, DotName annotationName) {
        if (target == null) {
            return null;
        }
        return target.annotation(annotationName);
    }

    private static @Nullable AnnotationInstance firstNonNull(@Nullable AnnotationInstance... candidates) {
        for (AnnotationInstance candidate : candidates) {
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }

    private static String stringAttribute(AnnotationInstance annotation, String attributeName, String defaultValue) {
        AnnotationValue value = annotation.value(attributeName);
        if (value == null) {
            return defaultValue;
        }
        return Objects.requireNonNullElse(value.asString(), defaultValue);
    }

    private static int intAttribute(AnnotationInstance annotation, String attributeName, int defaultValue) {
        AnnotationValue value = annotation.value(attributeName);
        if (value == null) {
            return defaultValue;
        }
        return value.asInt();
    }
}
