package ug.go.nira.cancellation.common;

import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import ug.go.nira.cancellation.workflow.WorkflowJson;

/** JSON helpers for the JSON columns (stored as text on the entities). */
public final class Json {
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};
    private Json() {}

    public static String write(Object o) {
        try { return WorkflowJson.MAPPER.writeValueAsString(o); } catch (JacksonException e) { throw new IllegalStateException(e); }
    }
    public static Map<String, Object> readMap(String s) {
        try { return s == null || s.isBlank() ? new LinkedHashMap<>() : new LinkedHashMap<>(WorkflowJson.MAPPER.readValue(s, MAP)); }
        catch (JacksonException e) { throw new IllegalStateException(e); }
    }
}
