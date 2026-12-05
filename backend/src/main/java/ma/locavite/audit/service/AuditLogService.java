package ma.locavite.audit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.audit.domain.AuditLog;
import ma.locavite.audit.repository.AuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.Instant;

@Service
public class AuditLogService {
    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);
    private static final Duration MASS_DELETE_WINDOW = Duration.ofMinutes(5);

    private final AuditLogRepository repository;
    private final ObjectMapper objectMapper;

    @Value("${locavite.audit.mass-delete-threshold:10}")
    private int massDeleteThreshold;

    public AuditLogService(AuditLogRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long userId, String action, String entity, String entityId,
                       String ip, String userAgent, Object details) {
        record(userId, action, entity, entityId, ip, userAgent, null, null, details);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long userId, String action, String entity, String entityId,
                       String ip, String userAgent, Object oldValue, Object newValue, Object details) {
        persist(userId, action, entity, entityId, ip, userAgent, oldValue, newValue, details);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFromCurrentRequest(Long userId, String action, String entity, String entityId,
                                         Object oldValue, Object newValue, Object details) {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = attributes != null ? attributes.getRequest() : null;
        String ip = request != null ? request.getRemoteAddr() : null;
        String userAgent = request != null ? truncate(request.getHeader("User-Agent"), 512) : null;
        persist(userId, action, entity, entityId, ip, userAgent, oldValue, newValue, details);
    }

    private void persist(Long userId, String action, String entity, String entityId,
                         String ip, String userAgent, Object oldValue, Object newValue, Object details) {
        AuditLog auditLog = new AuditLog();
        auditLog.setUserId(userId);
        auditLog.setAction(action);
        auditLog.setEntity(entity);
        auditLog.setEntityId(entityId);
        auditLog.setIp(ip);
        auditLog.setUserAgent(userAgent);
        auditLog.setTimestamp(Instant.now());
        try {
            auditLog.setOldValue(serialize(oldValue));
            auditLog.setNewValue(serialize(newValue));
            auditLog.setDetails(objectMapper.writeValueAsString(details));
        } catch (Exception exception) {
            throw new IllegalStateException("Impossible de sérialiser le détail de l'audit", exception);
        }
        repository.save(auditLog);
        alertOnMassDeletion(userId, action, auditLog.getTimestamp());
    }

    private String serialize(Object value) throws Exception {
        return value == null ? null : objectMapper.writeValueAsString(value);
    }

    private void alertOnMassDeletion(Long userId, String action, Instant timestamp) {
        if (userId == null || !"USER_SOFT_DELETED".equals(action) || massDeleteThreshold < 1) {
            return;
        }
        long count = repository.countByUserIdAndActionAndTimestampAfter(
                userId, action, timestamp.minus(MASS_DELETE_WINDOW));
        if (count == massDeleteThreshold) {
            log.error("SECURITY ALERT: potential mass user deletion [actorUserId={}, count={}, windowMinutes={}]",
                    userId, count, MASS_DELETE_WINDOW.toMinutes());
        }
    }

    private String truncate(String value, int maxLength) {
        return value == null ? null : value.substring(0, Math.min(value.length(), maxLength));
    }
}
