package ug.go.nira.cancellation.workflow;

import java.util.*;
import ug.go.nira.cancellation.workflow.WorkflowDef.*;

/** Static validation run before a workflow definition can be published. Pure; no I/O. */
public final class WorkflowValidator {

    public static final Set<String> HOOKS = Set.of("SET_STOPLISTED", "SEND_STATUS_MA", "DEACTIVATE_ID", "REACTIVATE_ID", "CLEAR_STOPLIST");
    public static final Set<String> STRATEGIES = Set.of("ROUND_ROBIN", "LEGAL_OWNER", "KEEP");
    public static final Set<String> FIELD_TYPES = Set.of("text", "longtext", "date", "boolean", "ref", "number");
    public static final Set<String> DATE_LIMITS = Set.of("NOT_FUTURE", "NOT_PAST");
    public static final Set<String> GUARD_TYPES = Set.of("stageData", "caseField");
    public static final Set<String> SCOPES = Set.of("ASSIGNED", "OWNED", "REFERRED", "ALL", "REPORTER");
    public static final String SAME = "$SAME";
    public static final String SYSTEM = "SYSTEM";

    public record Result(List<String> errors, List<String> warnings) {
        public boolean ok() { return errors.isEmpty(); }
    }

    private WorkflowValidator() {}

    /**
     * @param knownRefTypes reference-data types that exist (null to skip this check)
     * @param knownEvents   notification events that have templates (null to skip this check)
     */
    public static Result validate(WorkflowDef d, Set<String> knownRefTypes, Set<String> knownEvents) {
        List<String> err = new ArrayList<>();
        List<String> warn = new ArrayList<>();
        if (d == null || d.statuses() == null || d.actions() == null || d.stages() == null || d.roles() == null
                || d.intake() == null || d.queues() == null) {
            return new Result(List.of("Definition must contain roles, intake, statuses, stages, actions and queues"), warn);
        }
        Set<String> statuses = new HashSet<>();
        d.statuses().forEach(s -> { if (!statuses.add(s.code())) err.add("Duplicate status " + s.code()); });
        Set<String> stages = new HashSet<>();
        d.stages().forEach(s -> { if (!stages.add(s.code())) err.add("Duplicate stage " + s.code()); });
        Set<String> actionCodes = new HashSet<>();
        d.actions().forEach(a -> { if (!actionCodes.add(a.code())) err.add("Duplicate action " + a.code()); });
        Set<String> roles = d.roles().keySet();

        for (Stage s : d.stages()) {
            if (s.timer() != null) {
                if (s.timer().days() <= 0) err.add("Stage " + s.code() + ": timer days must be positive");
                ActionDef exp = d.action(s.timer().onExpiry());
                if (exp == null) err.add("Stage " + s.code() + ": timer onExpiry action '" + s.timer().onExpiry() + "' does not exist");
                else if (!exp.system()) err.add("Stage " + s.code() + ": onExpiry action " + exp.code() + " must be a system action");
            }
        }

        Intake in = d.intake();
        if (!statuses.contains(in.initialStatus())) err.add("Intake initialStatus unknown: " + in.initialStatus());
        if (in.autoAction() != null && d.action(in.autoAction()) == null) err.add("Intake autoAction unknown: " + in.autoAction());
        if (in.autoAction() != null && d.action(in.autoAction()) != null && !d.action(in.autoAction()).from().contains(in.initialStatus()))
            err.add("Intake autoAction " + in.autoAction() + " cannot run from " + in.initialStatus());
        checkRoles(in.roles(), roles, "Intake", err);
        checkAssignee(in.assignee(), roles, "Intake", err);
        checkHooks(in.hooks(), "Intake", err);
        checkEvent(in.notifyEvent(), knownEvents, "Intake", warn);

        for (ActionDef a : d.actions()) {
            String w = "Action " + a.code();
            if (a.from() == null || a.from().isEmpty()) err.add(w + ": 'from' is empty");
            else for (String f : a.from()) if (!f.equals("*") && !statuses.contains(f)) err.add(w + ": unknown from-status " + f);
            if (a.to() == null || (!a.to().equals(SAME) && !statuses.contains(a.to()))) err.add(w + ": unknown to-status " + a.to());
            if (a.roles() == null || a.roles().isEmpty()) err.add(w + ": no roles");
            else for (String r : a.roles()) if (!r.equals(SYSTEM) && !roles.contains(r)) err.add(w + ": unknown role " + r);
            if (a.system() && !(a.roles() != null && a.roles().equals(List.of(SYSTEM)))) err.add(w + ": system action must have roles [SYSTEM] only");
            if (!a.system() && a.roles() != null && a.roles().contains(SYSTEM)) err.add(w + ": SYSTEM role only valid on system actions");
            for (String s : new String[]{a.opens(), a.records(), a.writesStage(), a.extendTimer()})
                if (s != null && !stages.contains(s)) err.add(w + ": unknown stage " + s);
            for (String s : a.closesOrEmpty()) if (!stages.contains(s)) err.add(w + ": closes unknown stage " + s);
            if (a.extendTimer() != null && stages.contains(a.extendTimer())) {
                Stage st = d.stage(a.extendTimer());
                if (st.timer() == null || st.timer().extend() == null) err.add(w + ": stage " + st.code() + " has no extendable timer");
            }
            if (a.builtin() != null && !a.builtin().equals("REASSIGN")) err.add(w + ": unknown builtin " + a.builtin());
            if (a.builtin() == null && a.assignee() == null) err.add(w + ": assignee rule missing");
            checkAssignee(a.assignee(), roles, w, err);
            checkHooks(a.hooks(), w, err);
            checkEvent(a.notifyEvent(), knownEvents, w, warn);
            Set<String> fieldNames = new HashSet<>();
            for (Field f : a.fieldsOrEmpty()) {
                if (!fieldNames.add(f.name())) err.add(w + ": duplicate field " + f.name());
                if (!FIELD_TYPES.contains(f.type())) err.add(w + ": field " + f.name() + " has unknown type " + f.type());
                if (f.dateLimit() != null && (!"date".equals(f.type()) || !DATE_LIMITS.contains(f.dateLimit())))
                    err.add(w + ": field " + f.name() + " has an invalid dateLimit " + f.dateLimit());
                if ("ref".equals(f.type())) {
                    if (f.refType() == null) err.add(w + ": ref field " + f.name() + " needs refType");
                    else if (knownRefTypes != null && !knownRefTypes.contains(f.refType())) err.add(w + ": field " + f.name() + " uses unknown reference type " + f.refType());
                }
            }
            for (Guard g : a.guardsOrEmpty()) {
                if (!GUARD_TYPES.contains(g.type())) err.add(w + ": unknown guard type " + g.type());
                if (g.stage() != null && !stages.contains(g.stage())) err.add(w + ": guard references unknown stage " + g.stage());
                if (g.message() == null || g.message().isBlank()) warn.add(w + ": guard has no message");
            }
            if (a.documentWhen() != null && !stages.contains(a.documentWhen().stage()) && !"SUBMISSION".equals(a.documentWhen().stage()))
                err.add(w + ": documentWhen references unknown stage " + a.documentWhen().stage());
            if (a.derived()) warn.add(w + ": marked derived (working decision, not in BRD 8.2) - confirm with the client");
        }

        for (QueueDef q : d.queues()) {
            for (String s : q.statuses()) if (!statuses.contains(s)) err.add("Queue " + q.code() + ": unknown status " + s);
            checkRoles(q.roles(), roles, "Queue " + q.code(), err);
            if (!SCOPES.contains(q.scope())) err.add("Queue " + q.code() + ": unknown scope " + q.scope());
        }

        // Reachability and dead ends
        if (statuses.contains(in.initialStatus())) {
            Set<String> seen = new HashSet<>();
            Deque<String> todo = new ArrayDeque<>(List.of(in.initialStatus()));
            while (!todo.isEmpty()) {
                String cur = todo.pop();
                if (!seen.add(cur)) continue;
                for (ActionDef a : d.actions()) {
                    boolean applies = a.from() != null && (a.from().contains(cur) || a.from().contains("*"));
                    if (applies && a.to() != null && !a.to().equals(SAME) && statuses.contains(a.to())) todo.push(a.to());
                }
            }
            for (Status s : d.statuses()) if (!seen.contains(s.code())) err.add("Status " + s.code() + " is unreachable from " + in.initialStatus());
        }
        for (Status s : d.statuses()) {
            boolean hasOut = d.actions().stream().anyMatch(a -> a.from() != null && a.from().contains(s.code()) && !a.system()
                    || a.from() != null && a.from().contains(s.code()) && a.system());
            if (!hasOut && !s.terminal() && !s.fin()) err.add("Status " + s.code() + " is a dead end: no outgoing action and not marked terminal/final");
        }
        // Statuses where only system actions leave and no timer can fire them
        for (Status s : d.statuses()) {
            List<ActionDef> out = d.actions().stream().filter(a -> a.from() != null && a.from().contains(s.code())).toList();
            if (!out.isEmpty() && out.stream().allMatch(ActionDef::system)) {
                boolean timerDriven = out.stream().anyMatch(a -> d.stages().stream().anyMatch(st -> st.timer() != null && a.code().equals(st.timer().onExpiry())));
                if (!timerDriven && !s.code().equals(in.initialStatus()))
                    warn.add("Status " + s.code() + " can only be left by system actions that no timer triggers (needs an external trigger)");
            }
        }
        return new Result(err, warn);
    }

    private static void checkRoles(List<String> rs, Set<String> roles, String w, List<String> err) {
        if (rs == null) return;
        for (String r : rs) if (!roles.contains(r)) err.add(w + ": unknown role " + r);
    }
    private static void checkAssignee(Assignee a, Set<String> roles, String w, List<String> err) {
        if (a == null) return;
        if (!STRATEGIES.contains(a.strategy())) err.add(w + ": unknown assignee strategy " + a.strategy());
        if ("ROUND_ROBIN".equals(a.strategy()) && (a.role() == null || !roles.contains(a.role()))) err.add(w + ": ROUND_ROBIN needs a known role");
    }
    private static void checkHooks(List<String> hs, String w, List<String> err) {
        if (hs == null) return;
        for (String h : hs) if (!HOOKS.contains(h)) err.add(w + ": unknown hook " + h);
    }
    /** A missing template is a warning, not an error: at run time an event without a template simply sends nothing. */
    private static void checkEvent(String ev, Set<String> known, String w, List<String> warn) {
        if (ev != null && known != null && !known.contains(ev)) warn.add(w + ": notification event " + ev + " has no template, so no message will be sent");
    }
}
