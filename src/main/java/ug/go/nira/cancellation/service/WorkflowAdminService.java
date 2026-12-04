package ug.go.nira.cancellation.service;

import java.util.List;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.workflow.WorkflowDef;
import ug.go.nira.cancellation.workflow.WorkflowValidator;

/** Workflow configuration management (administrators only). */
public interface WorkflowAdminService {
    WorkflowDef activeDefinition();
    List<VersionInfo> versions(Actor actor);
    WorkflowValidator.Result validate(Actor actor, WorkflowDef definition);
    DraftResult saveDraft(Actor actor, WorkflowDef definition, String comment);
    PublishResult publish(Actor actor, int version);
    DraftResult copyToDraft(Actor actor, int version);
}
