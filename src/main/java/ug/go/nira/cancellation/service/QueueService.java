package ug.go.nira.cancellation.service;

import java.util.List;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;

public interface QueueService {
    List<QueueSummary> queues(Actor actor);
    PageDto<CaseListItem> cases(Actor actor, String queueCode, int page, int size);
}
