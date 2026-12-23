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
    public PageDto<CaseListItem> cases(Actor actor, String queueCode, int page, int size, String text, String reasonCode, String status) {
        QueueDef q = workflows.active().def().queue(queueCode);
        if (q == null || !actor.hasAny(q.roles())) throw ApiException.notFound("Queue");
        int s = Math.min(Math.max(size, 1), 100), p = Math.max(page, 0);
        Page<CaseEntity> result = cases.findAll(spec(q, actor).and(filters(text, reasonCode, status)), PageRequest.of(p, s, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageDto<>(result.getContent().stream().map(CaseMapper::item).toList(), result.getTotalElements(), p, s);
    }

    @Override
    public List<String> statuses(Actor actor, String queueCode) {
        QueueDef q = workflows.active().def().queue(queueCode);
        if (q == null || !actor.hasAny(q.roles())) throw ApiException.notFound("Queue");
        // a queue with no status list (e.g. All applications) can hold any status
        if (q.statuses() == null || q.statuses().isEmpty()) return workflows.active().def().statuses().stream().map(st -> st.code()).toList();
        return q.statuses();
    }

    /** Text search is deliberately narrow: request id (partial) or the full NIN/AIN, so a list cannot be used to guess identifiers digit by digit. */
    private static Specification<CaseEntity> filters(String text, String reasonCode, String status) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (text != null && !text.isBlank()) {
                String t = text.trim();
                String like = "%" + t.toLowerCase(java.util.Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                ps.add(cb.or(cb.like(cb.lower(root.get("applicationId")), like, '\\'), cb.equal(root.get("idValue"), t.toUpperCase(java.util.Locale.ROOT))));
            }
            if (reasonCode != null && !reasonCode.isBlank()) ps.add(cb.equal(root.get("reasonCode"), reasonCode.trim()));
            if (status != null && !status.isBlank()) ps.add(cb.equal(root.get("status"), status.trim()));
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    private static Specification<CaseEntity> spec(QueueDef q, Actor actor) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (q.statuses() != null && !q.statuses().isEmpty()) ps.add(root.get("status").in(q.statuses()));
            switch (q.scope()) {
                case "ASSIGNED" -> ps.add(cb.equal(root.get("assignedToId"), actor.id()));
                case "OWNED" -> ps.add(cb.equal(root.get("ownerId"), actor.id()));
                case "REPORTER" -> ps.add(cb.equal(root.get("reporterId"), actor.id()));
                // the person who sent the case to the district (a supervisor too), or its owning Legal Officer
                case "REFERRED" -> ps.add(cb.or(cb.equal(root.get("ownerId"), actor.id()),
                        cb.equal(cb.function("jsonb_extract_path_text", String.class, root.get("attrs"),
                                cb.literal(ug.go.nira.cancellation.service.AssignmentService.REFERRER_ATTR), cb.literal("id")), actor.id())));
                default -> { /* ALL */ }
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }
}
