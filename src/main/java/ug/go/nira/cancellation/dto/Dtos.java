package ug.go.nira.cancellation.dto;

import jakarta.validation.constraints.NotBlank;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import ug.go.nira.cancellation.workflow.WorkflowDef;

/** Request and response shapes of the API. Entities never leave the service layer. */
public final class Dtos {
    private Dtos() {}

    // ---- requests
    public record CreateCaseRequest(String idType, String idValue, LocalDate dateOfBirth, String reasonCode, String reasonComment,
                                    String requestingEntity, String requestingEntityOther, String contactEmail,
                                    String contactCountryCode, String contactPhone, List<UUID> documentIds, Boolean termsAccepted) {}

    public record ActionCommand(@NotBlank String action, Long expectedVersion, String comment, Map<String, Object> data, List<UUID> documentIds) {}

    /** What an action receives once the command has been unpacked. */
    public record ActionInput(String comment, Map<String, Object> data, List<UUID> documentIds) {
        public static final ActionInput EMPTY = new ActionInput(null, null, null);
        public Map<String, Object> dataOrEmpty() { return data == null ? Map.of() : data; }
        public List<UUID> docsOrEmpty() { return documentIds == null ? List.of() : documentIds; }
    }

    public record RefItemUpdate(String label, Boolean active, Integer sortOrder, Map<String, Object> meta) {}

    // ---- responses
    public record Me(String id, String name, Set<String> roles) {}
    /** What the national register holds for the person on a case (ID Details screen). Documents are names only. */
    public record IdDetails(String idType, String idValue, String surname, String givenName, String otherName, String registrationType, String gender,
                            String maritalStatus, String nationality, LocalDate dateOfBirth, String country, String district, String county,
                            String subCounty, String parish, String village, String address, List<String> documents) {}
    /** Checks a NIN/AIN before a stop-listing is submitted. */
    public record IdValidationRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 50) @jakarta.validation.constraints.Pattern(regexp = "\\s*[A-Za-z0-9]+\\s*") String idValue,
                                      LocalDate dateOfBirth) {}
    /** status is VALID, NOT_FOUND, DECEASED or ALREADY_OPEN (an open case exists); idType is set unless NOT_FOUND. */
    public record IdValidationResult(String status, String idType, String message) {}
    public record CaseOutcome(String applicationId, String status, long version) {}
    public record CaseListItem(String applicationId, String idType, String idValueMasked, String status, String reasonCode,
                               String assignedToName, OffsetDateTime createdAt, OffsetDateTime stageDueAt,
                               /** Set once a reversal was requested: the reason chosen then (a REVERSAL_REASON code). */ String reversalReasonCode) {}
    public record PageDto<T>(List<T> items, long total, int page, int size) {}
    public record QueueSummary(String code, String label, long count) {}

    public record CaseHeader(String applicationId, String idType, String idValue, LocalDate dateOfBirth, String status, int workflowVersion,
                             String reasonCode, String reasonComment, String requestingEntity, String requestingEntityOther,
                             String reporterName, String assignedToId, String assignedToName, String assignedToRole,
                             OffsetDateTime stageDueAt, OffsetDateTime closedAt, long version, OffsetDateTime createdAt) {}
    public record StageView(int seq, String stageCode, String state, String assignedToName, String assignedToRole, String unitCode,
                            OffsetDateTime openedAt, OffsetDateTime dueAt, int extendedCount, String outcome, String comments,
                            OffsetDateTime closedAt, Map<String, Object> data) {}
    public record EventView(int eventSeq, String action, String fromStatus, String toStatus, String actorName, String actorRole,
                            String comment, Map<String, Object> details, OffsetDateTime at) {}
    public record DocView(UUID id, String docType, String fileName, long sizeBytes, int stageSeq, OffsetDateTime uploadedAt) {}
    public record ActionOption(String code, String label, boolean enabled, String reason, List<WorkflowDef.Field> fields,
                               boolean commentRequired, List<String> requiredDocuments,
                               /** Documents needed only for some answers, e.g. the newspaper publication when a notice was not served. */
                               WorkflowDef.DocumentWhen documentWhen) {}
    public record CaseDetail(CaseHeader header, String statusLabel, List<StageView> stages, List<EventView> events,
                             List<DocView> documents, List<ActionOption> actions) {}

    public record RefItem(String code, String label, boolean active, int sortOrder, Map<String, Object> meta) {}
    public record VersionInfo(int version, String state, String comment, String createdBy, OffsetDateTime createdAt, OffsetDateTime activatedAt) {}
    public record DraftResult(int version, List<String> warnings) {}
    public record PublishResult(int active, List<String> warnings) {}
    public record GuestToken(String token) {}
    public record UploadResult(UUID id, String docType, String fileName, long sizeBytes) {}
    public record DocumentContent(String fileName, String contentType, InputStream stream) {}
}
