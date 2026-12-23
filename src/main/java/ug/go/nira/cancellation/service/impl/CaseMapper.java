package ug.go.nira.cancellation.service.impl;

import ug.go.nira.cancellation.common.Json;
import ug.go.nira.cancellation.domain.*;
import ug.go.nira.cancellation.dto.Dtos.*;

/** Entity to DTO conversion. Entities never leave the service layer. */
final class CaseMapper {
    private CaseMapper() {}

    static CaseHeader header(CaseEntity c) {
        return new CaseHeader(c.getApplicationId(), c.getIdType(), c.getIdValue(), c.getDateOfBirth(), c.getStatus(), c.getWorkflowVersion(),
                c.getReasonCode(), c.getReasonComment(), c.getRequestingEntity(), c.getRequestingEntityOther(), c.getReporterName(),
                c.getAssignedToId(), c.getAssignedToName(), c.getAssignedToRole(), c.getStageDueAt(), c.getClosedAt(), c.getVersion(), c.getCreatedAt());
    }

    static CaseListItem item(CaseEntity c) {
        String v = c.getIdValue();
        String masked = v.length() <= 4 ? "****" : "*".repeat(v.length() - 4) + v.substring(v.length() - 4);
        return new CaseListItem(c.getApplicationId(), c.getIdType(), masked, c.getStatus(), c.getReasonCode(), c.getAssignedToName(),
                c.getCreatedAt(), c.getStageDueAt(), reversalReason(c));
    }

    private static String reversalReason(CaseEntity c) {
        Object r = Json.readMap(c.getAttrs()).get("reversalReason");
        return r == null ? null : r.toString();
    }

    static CaseOutcome outcome(CaseEntity c) { return new CaseOutcome(c.getApplicationId(), c.getStatus(), c.getVersion()); }

    static StageView stage(StageRecordEntity s) {
        return new StageView(s.getSeq(), s.getStageCode(), s.getState(), s.getAssignedToName(), s.getAssignedToRole(), s.getUnitCode(),
                s.getOpenedAt(), s.getDueAt(), s.getExtendedCount(), s.getOutcome(), s.getComments(), s.getClosedAt(), Json.readMap(s.getData()));
    }

    static EventView event(CaseEventEntity e) {
        return new EventView(e.getEventSeq(), e.getAction(), e.getFromStatus(), e.getToStatus(), e.getActorName(), e.getActorRole(),
                e.getComment(), Json.readMap(e.getDetails()), e.getAt());
    }

    static DocView document(DocumentEntity d) {
        return new DocView(d.getId(), d.getDocType(), d.getFileName(), d.getSizeBytes(), d.getStageSeq() == null ? 0 : d.getStageSeq(), d.getUploadedAt());
    }
}
