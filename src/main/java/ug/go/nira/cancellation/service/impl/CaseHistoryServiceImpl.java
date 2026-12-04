package ug.go.nira.cancellation.service.impl;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import ug.go.nira.cancellation.common.Json;
import ug.go.nira.cancellation.domain.CaseEventEntity;
import ug.go.nira.cancellation.repository.CaseEventRepository;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.CaseHistoryService;

@Service
@RequiredArgsConstructor
class CaseHistoryServiceImpl implements CaseHistoryService {
    private final CaseEventRepository events;

    @Override public int nextSequence(UUID caseId) { return events.nextSeq(caseId); }

    @Override
    public void record(UUID caseId, int seq, String action, String fromStatus, String toStatus, Actor actor, String comment,
                       Map<String, Object> details, OffsetDateTime at) {
        CaseEventEntity e = new CaseEventEntity();
        e.setCaseId(caseId);
        e.setEventSeq(seq);
        e.setAction(action);
        e.setFromStatus(fromStatus);
        e.setToStatus(toStatus);
        e.setActorId(actor.id());
        e.setActorName(actor.name());
        e.setActorRole(actor.primaryRole());
        e.setComment(comment);
        e.setDetails(Json.write(details == null ? Map.of() : details));
        e.setCorrelationId(MDC.get("correlationId"));
        e.setAt(at);
        events.save(e);
    }
}
