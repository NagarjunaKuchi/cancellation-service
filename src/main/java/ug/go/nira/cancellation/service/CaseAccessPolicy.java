package ug.go.nira.cancellation.service;

import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.security.Actor;

/** Who may see a case. */
public interface CaseAccessPolicy {
    boolean canView(Actor actor, CaseEntity c);
    /** @throws ug.go.nira.cancellation.common.ApiException 404 when the actor may not see the case (existence is not revealed) */
    void requireView(Actor actor, CaseEntity c);
}
