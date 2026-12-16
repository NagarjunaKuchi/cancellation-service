package ug.go.nira.cancellation.service;

import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;

/** Reads from the national ID register on behalf of the portal. */
public interface IdentityService {
    /** Is this NIN/AIN registered and alive? Only roles that may submit a stop-listing can ask. */
    IdValidationResult validate(Actor actor, IdValidationRequest request);
    /** Register details for the person on a case; the caller must be allowed to view that case. */
    IdDetails details(Actor actor, String applicationId);
}
