package ma.locavite.admin.export;

import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.argThat;

class AdminExportReadyListenerTest {

    @Test
    void emailsTheReadyExportLinkToItsRequestingAdmin() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        AdminExportReadyListener listener = new AdminExportReadyListener(mailSender);
        ExportReadyEvent event = new ExportReadyEvent(
                17L, "admin@locavite.ma", "payments_2026-05-12.csv", "https://minio/exports/signed");

        listener.notifyAdmin(event);

        verify(mailSender).send(argThat((SimpleMailMessage mail) ->
                mail.getTo() != null
                        && mail.getTo().length == 1
                        && "admin@locavite.ma".equals(mail.getTo()[0])
                        && mail.getText().contains("https://minio/exports/signed")
                        && mail.getText().contains("pendant 24 heures")
        ));
    }
}
