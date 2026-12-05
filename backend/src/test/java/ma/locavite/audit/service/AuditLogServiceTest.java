package ma.locavite.audit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.audit.domain.AuditLog;
import ma.locavite.audit.repository.AuditLogRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.argThat;

class AuditLogServiceTest {
    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    private final AuditLogService service = new AuditLogService(repository, new ObjectMapper());

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void recordFromCurrentRequestPersistsBeforeAndAfterValuesAndHttpMetadata() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/admin/users/42/role");
        request.setRemoteAddr("198.51.100.24");
        request.addHeader("User-Agent", "audit-test-agent");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        service.recordFromCurrentRequest(
                7L,
                "USER_ROLE_CHANGE",
                "USER",
                "42",
                Map.of("role", "CLIENT"),
                Map.of("role", "ADMIN"),
                Map.of("source", "admin")
        );

        verify(repository).save(argThat(log ->
                log.getUserId().equals(7L)
                        && log.getIp().equals("198.51.100.24")
                        && log.getUserAgent().equals("audit-test-agent")
                        && log.getAction().equals("USER_ROLE_CHANGE")
                        && log.getOldValue().equals("{\"role\":\"CLIENT\"}")
                        && log.getNewValue().equals("{\"role\":\"ADMIN\"}")
                        && log.getTimestamp() != null
        ));
    }
}
