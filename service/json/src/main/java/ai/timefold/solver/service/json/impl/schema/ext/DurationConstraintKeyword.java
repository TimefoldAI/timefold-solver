package ai.timefold.solver.service.json.impl.schema.ext;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.AbstractKeyword;
import com.networknt.schema.JsonNodePath;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonValidator;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.ValidationContext;

/**
 * Custom JSON Schema keyword for validating ISO-8601 duration bounds.
 */
public final class DurationConstraintKeyword extends AbstractKeyword {

    public static final String NON_NEGATIVE_DURATION = "x-nonNegativeDuration";
    public static final String POSITIVE_DURATION = "x-positiveDuration";

    private final boolean allowZero;

    public DurationConstraintKeyword(String keyword, boolean allowZero) {
        super(keyword);
        this.allowZero = allowZero;
    }

    @Override
    public JsonValidator newValidator(SchemaLocation schemaLocation, JsonNodePath evaluationPath, JsonNode schemaNode,
            JsonSchema parentSchema, ValidationContext validationContext) {
        return new DurationConstraintValidator(schemaLocation, evaluationPath, schemaNode, parentSchema,
                this, validationContext, allowZero);
    }
}
