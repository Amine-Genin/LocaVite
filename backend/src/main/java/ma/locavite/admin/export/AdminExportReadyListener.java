package ma.locavite.admin.export;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.context.event.EventListener;

@Component
public class AdminExportReadyListener {
    private static final Logger log = LoggerFactory.getLogger(AdminExportReadyListener.class);

    private final JavaMailSender mailSender;

    public AdminExportReadyListener(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @EventListener
    public void notifyAdmin(ExportReadyEvent event) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(event.email());
        message.setSubject("Votre export LocaVite est prêt");
        message.setText("Le rapport " + event.filename() + " est prêt et sera disponible pendant 24 heures.\n\n"
                + event.downloadUrl());
        try {
            mailSender.send(message);
        } catch (MailException exception) {
            log.error("Impossible d'envoyer la notification de fin d'export [adminId={}]", event.adminId(), exception);
        }
    }
}
