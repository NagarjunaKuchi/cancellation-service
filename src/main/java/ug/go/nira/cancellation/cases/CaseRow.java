package ug.go.nira.cancellation.cases;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** cs_case row. attrs is raw JSON text. */
public record CaseRow(UUID id, String applicationId, String idType, String idValue, LocalDate dateOfBirth, String status,
                      int workflowVersion, String reasonCode, String reasonComment, String requestingEntity,
                      String requestingEntityOther, String reporterId, String reporterName, String contactEmail,
                      String contactCountryCode, String contactPhone, String assignedToId, String assignedToName,
                      String assignedToRole, OffsetDateTime assignedAt, OffsetDateTime stageDueAt, String attrs,
                      OffsetDateTime closedAt, long version, OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
