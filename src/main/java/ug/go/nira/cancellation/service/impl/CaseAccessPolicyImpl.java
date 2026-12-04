package ug.go.nira.cancellation.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.CaseAccessPolicy;
import ug.go.nira.cancellation.service.WorkflowService;

@Service
@RequiredArgsConstructor
class CaseAccessPolicyImpl implements CaseAccessPolicy {
    private final WorkflowService workflows;

    @Override
    public boolean canView(Actor actor, CaseEntity c) {
        var roles = workflows.get(c.getWorkflowVersion()).def().roles();
        for (String r : actor.roles()) {
            var role = roles.get(r);
            if (role != null && role.searchAll()) return true;
        }
        return actor.id().equals(c.getAssignedToId()) || actor.id().equals(c.getReporterId()) || actor.id().equals(c.getOwnerId());
    }

    @Override
    public void requireView(Actor actor, CaseEntity c) {
        if (!canView(actor, c)) throw ApiException.notFound("Case");     // existence is not revealed
    }
}
