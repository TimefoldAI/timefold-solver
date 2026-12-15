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
 * Validates ISO-8601 duration strings for the {@code x-durationBound} extension.
 */
public final class DurationBoundValidator extends BaseJsonValidator {

    private final DurationBound bound;

    public DurationBoundValidator(SchemaLocation schemaLocation, JsonNodePath evaluationPath, JsonNode schemaNode,
            JsonSchema parentSchema, Keyword keyword, ValidationContext validationContext) {
        super(schemaLocation, evaluationPath, schemaNode, parentSchema,
                CustomErrorMessageType.of(keyword.getValue()), keyword, validationContext, false);
        if (schemaNode == null || !schemaNode.isTextual()) {
            throw new IllegalArgumentException(
                    "The '%s' extension value (%s) must be a string. Supported values are: %s."
                            .formatted(DurationBoundKeyword.KEYWORD, schemaNode, DurationBound.allowedValues()));
        }
        this.bound = DurationBound.fromValue(schemaNode.textValue());
    }

    @Override
    public Set<ValidationMessage> validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
            JsonNodePath instanceLocation) {
        if (node == null || node.isNull() || !node.isTextual()) {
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
        if (!bound.isSatisfiedBy(duration)) {
            return error(executionContext, node, instanceLocation,
                    "{0}: must be a " + bound.description() + " duration, got {1}", rawDuration);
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
