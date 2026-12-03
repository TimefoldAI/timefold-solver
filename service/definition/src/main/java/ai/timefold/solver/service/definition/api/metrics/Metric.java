package ai.timefold.solver.service.definition.api.metrics;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares OpenAPI and model descriptor metadata for a metric member on a
 * {@link ModelInputMetrics} or {@link ModelOutputMetrics} type.
 * <p>
 * At build time, the Quarkus deployment extension expands this annotation into the
 * equivalent OpenAPI schema properties ({@code title}, {@code description}, {@code format},
 * {@code readOnly = true}, {@code minimum}, {@code example}, {@code x-tf-example}, and {@code x-tf-priority}).
 */
@Target({ ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
public @interface Metric {

    /**
     * Human-readable display title of the metric.
     *
     * @return the metric title
     */
    String title();

    /**
     * Human-readable description of what the metric represents.
     *
     * @return the metric description
     */
    String description();

    /**
     * Example value used for both the OpenAPI {@code example} property and the
     * {@code x-tf-example} extension.
     *
     * @return the example value
     */
    String example();

    /**
     * Data format of the metric, typically one of {@link DataFormat.Values}.
     *
     * @return the metric data format
     */
    String format() default DataFormat.Values.NUMBER;

    /**
     * Minimum allowed value for the metric schema, or {@code ""} to omit the minimum constraint.
     *
     * @return the minimum value as a decimal string, or {@code ""} to omit
     */
    String minimum() default "0";

    /**
     * Display priority of the metric ({@code x-tf-priority}).
     * When set to {@code -1} (the default), the 1-based declaration order is used.
     *
     * @return the metric priority, or {@code -1} to derive from declaration order
     */
    int priority() default -1;
}
