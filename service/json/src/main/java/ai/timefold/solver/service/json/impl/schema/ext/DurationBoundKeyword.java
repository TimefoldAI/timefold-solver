package ai.timefold.solver.service.json.impl.schema.ext;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.AbstractKeyword;
import com.networknt.schema.JsonNodePath;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonValidator;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.ValidationContext;

/**
 * Custom JSON Schema keyword for validating ISO-8601 duration bounds via {@code x-durationBound}.
 */
public final class DurationBoundKeyword extends AbstractKeyword {

    public static final String KEYWORD = "x-durationBound";

    public DurationBoundKeyword() {
        super(KEYWORD);
    }

    @Override
    public JsonValidator newValidator(SchemaLocation schemaLocation, JsonNodePath evaluationPath, JsonNode schemaNode,
            JsonSchema parentSchema, ValidationContext validationContext) {
        return new DurationBoundValidator(schemaLocation, evaluationPath, schemaNode, parentSchema,
                this, validationContext);
    }
}
