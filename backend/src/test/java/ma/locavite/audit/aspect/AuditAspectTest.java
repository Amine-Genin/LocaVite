package ma.locavite.audit.aspect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import ma.locavite.audit.annotation.Auditable;
import ma.locavite.audit.service.AuditLogService;
import ma.locavite.vehicle.service.CurrentUserService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuditAspectTest {
    private final AuditLogService auditLogService = mock(AuditLogService.class);
    private final CurrentUserService currentUserService = mock(CurrentUserService.class);
    private final AuditAspect aspect = new AuditAspect(
            auditLogService, currentUserService, new ObjectMapper());

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void recordsSuccessfulAdminActionWithActorRequestAndResultId() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/admin/users/17");
        request.setRemoteAddr("198.51.100.24");
        request.addHeader("User-Agent", "audit-test-agent");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(currentUserService.getCurrentUserId()).thenReturn(Optional.of(9L));

        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        Signature signature = mock(Signature.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.toShortString()).thenReturn("AdminUserController.updateUser()");
        when(joinPoint.getArgs()).thenReturn(new Object[0]);
        when(joinPoint.proceed()).thenReturn(new LoggedResult(17L, "updated"));

        Method method = AuditedActions.class.getMethod("updateUser");
        aspect.audit(joinPoint, method.getAnnotation(Auditable.class));

        org.mockito.ArgumentCaptor<Object> newValue = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(auditLogService).record(
                eq(9L),
                eq("ADMIN_USER_UPDATE"),
                eq("User"),
                eq("17"),
                eq("198.51.100.24"),
                eq("audit-test-agent"),
                isNull(),
                newValue.capture(),
                any()
        );
        assertThat(newValue.getValue()).isInstanceOf(JsonNode.class);
        assertThat(((JsonNode) newValue.getValue()).path("name").asText()).isEqualTo("updated");
    }

    public static class AuditedActions {
        @Auditable(action = "ADMIN_USER_UPDATE", entity = "User", captureResult = true)
        public void updateUser() {
        }
    }

    private record LoggedResult(Long id, String name) {
    }
}
