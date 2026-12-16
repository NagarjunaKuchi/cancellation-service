package ug.go.nira.cancellation.service;

import java.util.List;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;

public interface QueueService {
    List<QueueSummary> queues(Actor actor);
    /**
     * One page of a queue. {@code text} matches the request id (contains, ignoring case) or the NIN/AIN (exact);
     * {@code reasonCode} and {@code status} narrow further. Blank values are ignored. The total is for the filtered list.
     */
    PageDto<CaseListItem> cases(Actor actor, String queueCode, int page, int size, String text, String reasonCode, String status);
    /** The statuses a queue can hold, for building its Status filter. */
    List<String> statuses(Actor actor, String queueCode);
}
