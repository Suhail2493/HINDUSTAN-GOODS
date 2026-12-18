package com.store.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.common.PagedResponse;
import com.store.security.SecurityUtils;
import com.store.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditLogService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(String action, String entityType, String entityId, Map<String, Object> details) {
        AuditLog entry = new AuditLog();
        UserPrincipal actor = SecurityUtils.currentUserOrNull();
        if (actor != null) {
            entry.setActorUserId(actor.getId());
            entry.setActorEmail(actor.getUsername());
            entry.setActorRoles(actor.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.joining(",")));
        }
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setIpAddress(resolveClientIp());
        if (details != null && !details.isEmpty()) {
            try {
                entry.setDetailsJson(objectMapper.writeValueAsString(details));
            } catch (JsonProcessingException ignored) {
                entry.setDetailsJson(details.toString());
            }
        }
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AuditLogDto> list(String entityType, String action, Pageable pageable) {
        Page<AuditLogDto> page = auditLogRepository.findFiltered(entityType, action, pageable)
                .map(a -> new AuditLogDto(
                        a.getId(),
                        a.getActorUserId(),
                        a.getActorEmail(),
                        a.getActorRoles(),
                        a.getAction(),
                        a.getEntityType(),
                        a.getEntityId(),
                        a.getDetailsJson(),
                        a.getIpAddress(),
                        a.getCreatedAt()
                ));
        return PagedResponse.from(page);
    }

    private String resolveClientIp() {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes servletAttrs) {
            HttpServletRequest req = servletAttrs.getRequest();
            String forwarded = req.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return req.getRemoteAddr();
        }
        return null;
    }

    public record AuditLogDto(
            Long id,
            Long actorUserId,
            String actorEmail,
            String actorRoles,
            String action,
            String entityType,
            String entityId,
            String detailsJson,
            String ipAddress,
            Instant createdAt
    ) {}
}
