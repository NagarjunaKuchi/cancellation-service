package ug.go.nira.cancellation.workflow;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/** Typed view of the JSON stored in cs_workflow_config.definition. Unknown properties are ignored (forward compatible). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WorkflowDef(String name, Map<String, Role> roles, Intake intake, List<Status> statuses,
                          List<Stage> stages, List<ActionDef> actions, List<QueueDef> queues) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Role(String label, String keycloakRole, boolean searchAll) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Status(String code, String label, String description, boolean terminal, @JsonProperty("final") boolean fin) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Timer(int days, String onExpiry, Extend extend) {
        public record Extend(int days, int maxTimes) {}
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Stage(String code, String label, Timer timer, String unitType) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Assignee(String strategy, String role, String unitFrom, boolean excludeReporter) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Guard(String type, String stage, String field, List<String> fields, @JsonProperty("equals") Object value,
                        List<String> whenStatusIn, String message) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Field(String name, String label, String type, boolean required, String refType, Integer maxLength,
                        Map<String, Object> requiredWhen, String bind,
                        /** For a date: NOT_FUTURE (today or earlier) or NOT_PAST (today or later); absent = any date. */ String dateLimit) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DocumentWhen(String field, @JsonProperty("equals") Object value, String stage, List<String> categories) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ActionDef(String code, String label, List<String> roles, List<String> from, String to,
                            boolean system, String opens, List<String> closes, String records, String writesStage,
                            String extendTimer, Assignee assignee, List<String> hooks, @JsonProperty("notify") String notifyEvent,
                            List<Guard> guards, boolean commentRequired, String documentStage,
                            DocumentWhen documentWhen, String builtin, Boolean assignedOnly,
                            List<Field> fields, boolean derived, String brd) {
        public boolean requiresAssignment() { return assignedOnly == null || assignedOnly; }
        public List<String> closesOrEmpty() { return closes == null ? List.of() : closes; }
        public List<String> hooksOrEmpty() { return hooks == null ? List.of() : hooks; }
        public List<Field> fieldsOrEmpty() { return fields == null ? List.of() : fields; }
        public List<Guard> guardsOrEmpty() { return guards == null ? List.of() : guards; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record QueueDef(String code, String label, List<String> statuses, List<String> roles, String scope) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Intake(List<String> roles, String initialStatus, String autoAction, Assignee assignee,
                         List<String> hooks, @JsonProperty("notify") String notifyEvent, String documentStage) {}

    public ActionDef action(String code) {
        return actions.stream().filter(a -> a.code().equals(code)).findFirst().orElse(null);
    }
    public Stage stage(String code) {
        return stages.stream().filter(s -> s.code().equals(code)).findFirst().orElse(null);
    }
    public Status status(String code) {
        return statuses.stream().filter(s -> s.code().equals(code)).findFirst().orElse(null);
    }
    public QueueDef queue(String code) {
        return queues.stream().filter(q -> q.code().equals(code)).findFirst().orElse(null);
    }
}
