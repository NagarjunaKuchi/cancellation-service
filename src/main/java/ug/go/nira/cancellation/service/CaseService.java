package ug.go.nira.cancellation.service;

import java.util.List;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;

public interface CaseService {
    /** Stop-lists a NIN/AIN (intake). Idempotent for the same key and caller. */
    CaseOutcome create(Actor actor, CreateCaseRequest request, String idempotencyKey);
    CaseDetail detail(Actor actor, String applicationId);
    /** Exact search by application number or NIN/AIN, limited to cases the actor may see. */
    List<CaseListItem> search(Actor actor, String query);
    /** Performs a workflow action on a case the actor can see. */
    CaseOutcome act(Actor actor, String applicationId, ActionCommand command);
}
