package ai.timefold.solver.service.json.impl.schema.ext;

import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.BaseJsonValidator;
import com.networknt.schema.CustomErrorMessageType;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.JsonNodePath;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.Keyword;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.ValidationContext;
import com.networknt.schema.ValidationMessage;

/**
 * Validates ISO-8601 duration strings for {@code x-nonNegativeDuration} and {@code x-positiveDuration}.
 */
public final class DurationConstraintValidator extends BaseJsonValidator {

    private final boolean enabled;
    private final boolean allowZero;

    public DurationConstraintValidator(SchemaLocation schemaLocation, JsonNodePath evaluationPath, JsonNode schemaNode,
            JsonSchema parentSchema, Keyword keyword, ValidationContext validationContext, boolean allowZero) {
        super(schemaLocation, evaluationPath, schemaNode, parentSchema,
                CustomErrorMessageType.of(keyword.getValue()), keyword, validationContext, false);
        this.enabled = isEnabled(schemaNode);
        this.allowZero = allowZero;
    }

    private static boolean isEnabled(JsonNode schemaNode) {
        if (schemaNode == null) {
            return false;
        }
        if (schemaNode.isBoolean()) {
            return schemaNode.booleanValue();
        }
        if (schemaNode.isTextual()) {
            return Boolean.parseBoolean(schemaNode.textValue().trim());
        }
        return false;
    }

    @Override
    public Set<ValidationMessage> validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
            JsonNodePath instanceLocation) {
        if (!enabled || node == null || node.isNull() || !node.isTextual()) {
            return Collections.emptySet();
        }
        var rawDuration = node.textValue();
        Duration duration;
        try {
            duration = Duration.parse(rawDuration);
        } catch (DateTimeParseException e) {
            return error(executionContext, node, instanceLocation,
                    "{0}: must be a valid ISO-8601 duration, got {1}", rawDuration);
        }
        if (duration.isNegative() || (!allowZero && duration.isZero())) {
            var requirement = allowZero ? "non-negative" : "positive";
            return error(executionContext, node, instanceLocation,
                    "{0}: must be a " + requirement + " duration, got {1}", rawDuration);
        }
        return Collections.emptySet();
    }

    private Set<ValidationMessage> error(ExecutionContext executionContext, JsonNode node,
            JsonNodePath instanceLocation, String message, String rawDuration) {
        return Collections.singleton(
                message()
                        .message(message)
                        .arguments(rawDuration)
                        .instanceNode(node)
                        .instanceLocation(instanceLocation)
                        .locale(executionContext.getExecutionConfig().getLocale())
                        .failFast(executionContext.isFailFast())
                        .build());
    }
}
