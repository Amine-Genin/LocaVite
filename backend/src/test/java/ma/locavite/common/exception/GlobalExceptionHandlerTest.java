package ma.locavite.common.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    @Test
    void preservesStatusCodesFromResponseStatusExceptions() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        var response = handler.handleResponseStatusException(
                new ResponseStatusException(HttpStatus.GONE, "Export expired"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.GONE);
        assertThat(response.getBody()).containsEntry("status", HttpStatus.GONE.value());
        assertThat(response.getBody()).containsEntry("message", "Export expired");
    }
}
