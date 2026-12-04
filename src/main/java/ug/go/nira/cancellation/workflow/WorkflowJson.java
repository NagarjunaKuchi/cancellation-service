package ug.go.nira.cancellation.workflow;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Mapper for workflow definitions: absent optional flags default to false instead of failing. */
public final class WorkflowJson {
    public static final JsonMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private WorkflowJson() {}

    /** Parses a stored definition; a malformed one is a 422 for the caller. */
    public static WorkflowDef parse(String json) {
        try { return MAPPER.readValue(json, WorkflowDef.class); }
        catch (tools.jackson.core.JacksonException e) {
            throw ug.go.nira.cancellation.common.ApiException.invalid("BAD_DEFINITION", "Workflow definition cannot be read: " + e.getOriginalMessage());
        }
    }
}
