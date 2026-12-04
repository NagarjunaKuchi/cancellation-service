package ug.go.nira.cancellation.service.impl;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.repository.CaseRepository;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.QueueService;
import ug.go.nira.cancellation.service.WorkflowService;
import ug.go.nira.cancellation.workflow.WorkflowDef.QueueDef;

/** Work queues are defined in the workflow (statuses + scope); this turns a definition into a query. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class QueueServiceImpl implements QueueService {
    private final CaseRepository cases;
    private final WorkflowService workflows;

    @Override
    public List<QueueSummary> queues(Actor actor) {
        List<QueueSummary> out = new ArrayList<>();
        for (QueueDef q : workflows.active().def().queues()) {
            if (!actor.hasAny(q.roles())) continue;
            out.add(new QueueSummary(q.code(), q.label(), cases.count(spec(q, actor))));
        }
        return out;
    }

    @Override
    public PageDto<CaseListItem> cases(Actor actor, String queueCode, int page, int size) {
        QueueDef q = workflows.active().def().queue(queueCode);
        if (q == null || !actor.hasAny(q.roles())) throw ApiException.notFound("Queue");
        int s = Math.min(Math.max(size, 1), 100), p = Math.max(page, 0);
        Page<CaseEntity> result = cases.findAll(spec(q, actor), PageRequest.of(p, s, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageDto<>(result.getContent().stream().map(CaseMapper::item).toList(), result.getTotalElements(), p, s);
    }

    private static Specification<CaseEntity> spec(QueueDef q, Actor actor) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (q.statuses() != null && !q.statuses().isEmpty()) ps.add(root.get("status").in(q.statuses()));
            switch (q.scope()) {
                case "ASSIGNED" -> ps.add(cb.equal(root.get("assignedToId"), actor.id()));
                case "OWNED" -> ps.add(cb.equal(root.get("ownerId"), actor.id()));
                case "REPORTER" -> ps.add(cb.equal(root.get("reporterId"), actor.id()));
                default -> { /* ALL */ }
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }
}
