package ug.go.nira.cancellation.service;

import java.util.Map;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.workflow.WorkflowDef;

/** Decides who a case is assigned to, following the assignee rule of a workflow action. */
public interface AssignmentService {
    /** Role whose first assignee becomes the case owner (working decision, not client-confirmed; see docs/09-open-questions). */
    String OWNER_ROLE = "LEGAL_OFFICER";

    /** Status during a district referral, and the case attribute that remembers who sent it there. */
    String DISTRICT_REVIEW = "DISTRICT_REVIEW";
    String REFERRER_ATTR = "districtReferrer";

    record Assigned(String id, String name, String role) {}

    /**
     * @param caseOrNull the case (null during intake, before it exists)
     * @return the new assignee, or null when the rule is KEEP
     */
    Assigned resolve(WorkflowDef wf, WorkflowDef.Assignee rule, CaseEntity caseOrNull, String reporterId, Map<String, Object> data);

    /**
     * Next active user of a role by round-robin (optionally within a unit, excluding one user).
     * Returns an Assigned with a null id when nobody is active: the case then stays unassigned in that role.
     */
    Assigned pick(WorkflowDef wf, String roleCode, String unit, String excludeUserId);
}
