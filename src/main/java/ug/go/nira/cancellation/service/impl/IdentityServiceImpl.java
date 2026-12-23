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
    private final ug.go.nira.cancellation.repository.CaseRepository cases;
    private final ug.go.nira.cancellation.service.CaseAccessPolicy access;

    @Override
    public IdValidationResult validate(Actor actor, IdValidationRequest r) {
        if (!actor.hasAny(workflows.active().def().intake().roles())) throw ApiException.forbidden("Your role cannot submit a stop-listing");
        // the identifier is never logged here: it is personal data
        String idValue = r.idValue().trim().toUpperCase(Locale.ROOT);
        var found = registry.find(idValue);
        if (found.isEmpty()) return new IdValidationResult("NOT_FOUND", null, "NIN/ AIN is not present in the system");
        if ("DECEASED".equals(found.get().status())) return new IdValidationResult("DECEASED", found.get().idType(), "NIN/ AIN is present, but the person is deceased");
        if (cases.existsByIdTypeAndIdValueAndClosedAtIsNull(found.get().idType(), idValue))
            return new IdValidationResult("ALREADY_OPEN", found.get().idType(), "An open case already exists for this NIN/ AIN");
        return new IdValidationResult("VALID", found.get().idType(), "NIN/ AIN is valid");
    }

    @Override
    public IdDetails details(Actor actor, String applicationId) {
        var c = cases.findByApplicationId(applicationId).orElseThrow(() -> ApiException.notFound("Case"));
        access.requireView(actor, c);
        return registry.profile(c.getIdValue()).map(p -> new IdDetails(p.idType(), p.idValue(), p.surname(), p.givenName(), p.otherName(), p.registrationType(),
                p.gender(), p.maritalStatus(), p.nationality(), p.dateOfBirth(), p.country(), p.district(), p.county(), p.subCounty(), p.parish(), p.village(),
                p.address(), p.documents())).orElseThrow(() -> ApiException.notFound("Register entry"));
    }
}
