package ug.go.nira.cancellation.service;

import java.util.*;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;

/** Reference data and settings (cs_ref_data). */
public interface ReferenceDataService {
    boolean isActive(String type, String code);
    String setting(String code, String defaultValue);
    boolean flag(String code, boolean defaultValue);
    int integer(String code, int defaultValue);
    Set<String> types();
    Set<String> notificationEvents();
    /** Mandatory document categories for a stage, as "STAGE|CATEGORY" codes. */
    List<String> mandatoryDocuments(String stage, String idType);
    /** Notification template meta (subject, body, ...) for an event and channel, if one is active. */
    Optional<Map<String, Object>> template(String event, String channel);
    List<RefItem> list(String type);
    void upsert(Actor actor, String type, String code, RefItemUpdate update);
}
