package ug.go.nira.cancellation.service.impl;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.common.Json;
import ug.go.nira.cancellation.domain.RefDataEntity;
import ug.go.nira.cancellation.dto.Dtos.RefItem;
import ug.go.nira.cancellation.dto.Dtos.RefItemUpdate;
import ug.go.nira.cancellation.repository.RefDataRepository;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.ReferenceDataService;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ReferenceDataServiceImpl implements ReferenceDataService {
    private static final String SETTING = "SETTING";
    private static final String TEMPLATE = "NOTIFICATION_TEMPLATE";

    private final RefDataRepository repository;
    private final Clock clock;

    @Override public boolean isActive(String type, String code) {
        return type != null && code != null && repository.existsByTypeAndCodeAndActiveTrue(type, code);
    }
    @Override public String setting(String code, String defaultValue) {
        return repository.findByTypeAndCode(SETTING, code).map(RefDataEntity::getLabel).orElse(defaultValue);
    }
    @Override public boolean flag(String code, boolean defaultValue) { return Boolean.parseBoolean(setting(code, String.valueOf(defaultValue))); }
    @Override public int integer(String code, int defaultValue) {
        try { return Integer.parseInt(setting(code, String.valueOf(defaultValue)).trim()); } catch (NumberFormatException e) { return defaultValue; }
    }
    @Override public Set<String> types() { return new HashSet<>(repository.findTypes()); }
    @Override public Set<String> notificationEvents() { return new HashSet<>(repository.findNotificationEvents()); }
    @Override public List<String> mandatoryDocuments(String stage, String idType) { return repository.findMandatoryDocumentCodes(stage, idType); }

    @Override public Optional<Map<String, Object>> template(String event, String channel) {
        return repository.findByTypeAndCode(TEMPLATE, event + "|" + channel).filter(RefDataEntity::isActive).map(r -> Json.readMap(r.getMeta()));
    }

    @Override public List<RefItem> list(String type) {
        return repository.findByTypeAndActiveTrueOrderBySortOrderAscLabelAsc(type).stream()
                .map(r -> new RefItem(r.getCode(), r.getLabel(), r.isActive(), r.getSortOrder(), Json.readMap(r.getMeta()))).toList();
    }

    @Override @Transactional
    public void upsert(Actor actor, String type, String code, RefItemUpdate u) {
        requireAdmin(actor);
        if (u.label() == null || u.label().isBlank()) throw ApiException.invalid("VALIDATION", "label is required");
        if (!type.matches("[A-Z_]{2,40}") || !code.matches("[A-Za-z0-9_|\\-]{1,100}")) throw ApiException.invalid("VALIDATION", "Invalid type or code");
        RefDataEntity e = repository.findByTypeAndCode(type, code).orElseGet(() -> { var n = new RefDataEntity(); n.setType(type); n.setCode(code); return n; });
        e.setLabel(u.label());
        e.setActive(u.active() == null || u.active());
        e.setSortOrder(u.sortOrder() == null ? 0 : u.sortOrder());
        e.setMeta(Json.write(u.meta() == null ? Map.of() : u.meta()));
        e.setUpdatedAt(OffsetDateTime.now(clock));
        e.setUpdatedBy(actor.id());
        repository.save(e);
    }

    private static void requireAdmin(Actor actor) {
        if (!actor.has("SYSTEM_ADMIN")) throw ApiException.forbidden("Administrator role required");
    }
}
