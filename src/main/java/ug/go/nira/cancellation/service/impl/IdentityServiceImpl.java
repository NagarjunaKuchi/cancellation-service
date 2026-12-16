package ug.go.nira.cancellation.service.impl;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.integration.Gateways;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.IdentityService;
import ug.go.nira.cancellation.service.WorkflowService;

@Service
@RequiredArgsConstructor
class IdentityServiceImpl implements IdentityService {
    private final Gateways.IdentityRegistry registry;
    private final WorkflowService workflows;

    @Override
    public IdValidationResult validate(Actor actor, IdValidationRequest r) {
        if (!actor.hasAny(workflows.active().def().intake().roles())) throw ApiException.forbidden("Your role cannot submit a stop-listing");
        // the identifier is never logged here: it is personal data
        var found = registry.find(r.idValue().trim().toUpperCase(Locale.ROOT));
        if (found.isEmpty()) return new IdValidationResult("NOT_FOUND", null, "NIN/ AIN is not present in the system");
        if ("DECEASED".equals(found.get().status())) return new IdValidationResult("DECEASED", found.get().idType(), "NIN/ AIN is present, but the person is deceased");
        return new IdValidationResult("VALID", found.get().idType(), "NIN/ AIN is valid");
    }
}
