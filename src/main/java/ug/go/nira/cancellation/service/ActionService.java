package ug.go.nira.cancellation.service;

import java.util.List;
import java.util.UUID;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;

/** The only way a case changes state. All behaviour comes from the case's pinned workflow definition. */
public interface ActionService {
    /** Performs a user action. {@code expectedVersion} (optional) rejects stale requests. */
    CaseEntity execute(UUID caseId, String actionCode, Long expectedVersion, Actor actor, ActionInput input);
    /** Performs a system action (timers, intake auto-action). */
    CaseEntity executeSystem(UUID caseId, String actionCode);
    /** Actions the actor could take now, with reasons for the disabled ones. */
    List<ActionOption> availableActions(CaseEntity c, Actor actor);
}
