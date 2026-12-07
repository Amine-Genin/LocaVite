package ma.locavite.notification.service;

import ma.locavite.auth.domain.User;
import ma.locavite.notification.domain.NotificationType;
import ma.locavite.reservation.domain.ContractLanguage;
import ma.locavite.reservation.domain.Reservation;
import ma.locavite.vehicle.domain.Vehicle;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Service
public class NotificationTemplateService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public String buildMessage(NotificationType type, ContractLanguage language,
                               Reservation reservation, Vehicle vehicle, User client) {
        ContractLanguage lang = (language != null) ? language : ContractLanguage.FR;
        String code = reservation != null && reservation.getCode() != null ? reservation.getCode() : "";
        String vehicule = resolveVehicleLabel(vehicle);
        String dateDebut = formatDate(reservation != null ? reservation.getDateDebut() : null);
        String dateFin = formatDate(reservation != null ? reservation.getDateFin() : null);
        String lieu = resolveLocation(reservation, vehicle);

        return render(type, lang, code, vehicule, dateDebut, dateFin, lieu);
    }

    public String render(NotificationType type, ContractLanguage language,
                         String code, String vehicule, String dateDebut, String dateFin, String lieu) {
        ContractLanguage lang = (language != null) ? language : ContractLanguage.FR;
        NotificationType notifType = (type != null) ? type : NotificationType.CONFIRMATION;

        return switch (notifType) {
            case CONFIRMATION -> lang == ContractLanguage.AR
                    ? String.format("لوكا فيت: تم تأكيد حجزكم رقم %s للسيارة %s من %s إلى %s. المكان: %s. شكراً لثقتكم!",
                    code, vehicule, dateDebut, dateFin, lieu)
                    : lang == ContractLanguage.EN
                    ? String.format("LocaVite: Your reservation %s for %s is confirmed from %s to %s. Pickup: %s. Thank you!",
                    code, vehicule, dateDebut, dateFin, lieu)
                    : String.format("LocaVite : Votre réservation %s pour le véhicule %s est confirmée du %s au %s. Lieu : %s. Merci de votre confiance !",
                    code, vehicule, dateDebut, dateFin, lieu);

            case REMINDER_J1 -> lang == ContractLanguage.AR
                    ? String.format("لوكا فيت: تذكير - يبدأ حجزكم رقم %s (%s) غداً %s في %s. يرجى إحضار رخصة القيادة وبطاقة الهوية.",
                    code, vehicule, dateDebut, lieu)
                    : lang == ContractLanguage.EN
                    ? String.format("LocaVite: Reminder - Your reservation %s (%s) starts tomorrow, %s at %s. Please bring your driving licence and ID.",
                    code, vehicule, dateDebut, lieu)
                    : String.format("LocaVite : Rappel - Votre réservation %s (%s) débute demain le %s à %s. Veuillez vous munir de votre permis et pièce d'identité.",
                    code, vehicule, dateDebut, lieu);

            case REMINDER_END_J1 -> lang == ContractLanguage.AR
                    ? String.format("لوكا فيت: تذكير - ينتهي إيجاركم رقم %s (%s) غداً %s. يرجى إعادة السيارة إلى %s.",
                    code, vehicule, dateFin, lieu)
                    : lang == ContractLanguage.EN
                    ? String.format("LocaVite: Reminder - Your rental %s (%s) ends tomorrow, %s. Please return the vehicle to %s.",
                    code, vehicule, dateFin, lieu)
                    : String.format("LocaVite : Rappel - Votre location %s (%s) se termine demain, le %s. Merci de restituer le véhicule à %s.",
                    code, vehicule, dateFin, lieu);

            case COMPLETION -> lang == ContractLanguage.AR
                    ? String.format("لوكا فيت: انتهت فترة إيجاركم رقم %s (%s). نتمنى أن تكون تجربتكم ممتعة. نراكم قريباً!",
                    code, vehicule)
                    : lang == ContractLanguage.EN
                    ? String.format("LocaVite: Your rental %s (%s) has ended. We hope you had a great experience. See you soon!",
                    code, vehicule)
                    : String.format("LocaVite : Votre location %s (%s) est terminée. Nous espérons que votre expérience a été agréable. À bientôt !",
                    code, vehicule);

            case CANCELLATION -> lang == ContractLanguage.AR
                    ? String.format("لوكا فيت: تم إلغاء حجزكم رقم %s للسيارة %s. لا تترددوا في الاتصال بنا لأي استفسار.",
                    code, vehicule)
                    : lang == ContractLanguage.EN
                    ? String.format("LocaVite: Your reservation %s for %s has been cancelled. Contact us if you have any questions.",
                    code, vehicule)
                    : String.format("LocaVite : Votre réservation %s pour le véhicule %s a été annulée. Contactez-nous pour toute question.",
                    code, vehicule);

            case REFUND -> lang == ContractLanguage.AR
                    ? String.format("لوكا فيت: تم إجراء استرداد بخصوص حجزكم رقم %s (%s). تم إرسال إشعار الدائن عبر البريد الإلكتروني.",
                    code, vehicule)
                    : lang == ContractLanguage.EN
                    ? String.format("LocaVite: A refund for reservation %s (%s) has been issued. Your credit note was emailed to you.",
                    code, vehicule)
                    : String.format("LocaVite : Un remboursement concernant votre réservation %s (%s) a été effectué. Votre avoir PDF a été envoyé par email.",
                    code, vehicule);

            case PAYMENT_SUCCESS -> lang == ContractLanguage.AR
                    ? String.format("LocaVite: تم تأكيد الدفع للمعاملة %s. فاتورتكم متاحة عبر الرابط التالي:", code)
                    : lang == ContractLanguage.EN
                    ? String.format("LocaVite: Payment %s was successful. Download your invoice here:", code)
                    : String.format("LocaVite : Le paiement %s a réussi. Téléchargez votre facture ici :", code);

            case PAYMENT_FAILED -> lang == ContractLanguage.AR
                    ? String.format("LocaVite: فشل الدفع للمعاملة %s. يرجى مراجعة بريدك الإلكتروني لإعادة المحاولة.", code)
                    : lang == ContractLanguage.EN
                    ? String.format("LocaVite: Payment %s failed. Check your email to retry.", code)
                    : String.format("LocaVite : Le paiement %s a échoué. Consultez votre email pour réessayer.", code);

            case CASH_PAYMENT_CONFIRMED -> lang == ContractLanguage.AR
                    ? String.format("LocaVite: تم تأكيد الدفع النقدي %s. تم إرسال الإيصال عبر البريد الإلكتروني.", code)
                    : lang == ContractLanguage.EN
                    ? String.format("LocaVite: Cash payment %s is confirmed. Your receipt has been emailed.", code)
                    : String.format("LocaVite : Le paiement en espèces %s est confirmé. Votre reçu a été envoyé par email.", code);

            default -> String.format("LocaVite : Événement %s concernant %s.", notifType, vehicule);
        };
    }

    public String invoiceLinkLabel(ContractLanguage language) {
        return switch (language != null ? language : ContractLanguage.FR) {
            case AR -> "رابط الفاتورة PDF:";
            case EN -> "Invoice PDF link:";
            default -> "Lien vers la facture PDF :";
        };
    }

    public String formatMoroccanPhoneNumber(String rawNumber) {
        if (rawNumber == null || rawNumber.isBlank()) {
            return "";
        }
        String cleaned = rawNumber.replaceAll("[^0-9+]", "");
        if (cleaned.startsWith("0") && cleaned.length() == 10) {
            return "+212" + cleaned.substring(1);
        }
        if (cleaned.startsWith("212") && !cleaned.startsWith("+212")) {
            return "+" + cleaned;
        }
        return cleaned;
    }

    private String resolveVehicleLabel(Vehicle vehicle) {
        if (vehicle == null) {
            return "Véhicule";
        }
        String brandName = (vehicle.getBrand() != null && vehicle.getBrand().getName() != null)
                ? vehicle.getBrand().getName() : "";
        String model = vehicle.getModele() != null ? vehicle.getModele() : "";
        String label = (brandName + " " + model).trim();
        return label.isEmpty() ? "Véhicule" : label;
    }

    private String formatDate(LocalDate date) {
        return (date != null) ? date.format(DATE_FORMATTER) : "";
    }

    private String resolveLocation(Reservation reservation, Vehicle vehicle) {
        if (vehicle != null && vehicle.getVille() != null && !vehicle.getVille().isBlank()) {
            return vehicle.getVille();
        }
        return "Notre agence LocaVite";
    }
}
