package ma.locavite.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.Set;

@Schema(description = "Représentation publique d'un utilisateur sans mot de passe")
public class UserResponse {

    @Schema(description = "Identifiant unique de l'utilisateur", example = "1")
    private Long id;

    @Schema(description = "Nom de famille", example = "Alaoui")
    private String nom;

    @Schema(description = "Prénom", example = "Fatima")
    private String prenom;

    @Schema(description = "Adresse email", example = "fatima.alaoui@example.com")
    private String email;

    @Schema(description = "Numéro de téléphone", example = "+212611223344")
    private String telephone;

    @Schema(description = "Préférence de notification (SMS, WHATSAPP, EMAIL, NONE)", example = "SMS")
    private String preferenceNotification;

    @Schema(description = "Consentement aux notifications (opt-in)", example = "true")
    private Boolean notificationOptIn;

    @Schema(description = "Langue préférée pour les notifications", example = "FR")
    private String preferredLanguage = "FR";

    @Schema(description = "Rôles attribués à l'utilisateur", example = "[\"CLIENT\", \"AGENCE\"]")
    private Set<String> roles;

    @Schema(description = "Date et heure d'inscription", example = "2026-10-17T14:30:00")
    private LocalDateTime createdAt;

    @Schema(description = "Statut actif du compte", example = "true")
    private Boolean active;

    @Schema(description = "Indicateur de suppression logique", example = "false")
    private Boolean deleted;

    public UserResponse() {
    }

    public UserResponse(Long id, String nom, String prenom, String email, String telephone, Set<String> roles, LocalDateTime createdAt) {
        this(id, nom, prenom, email, telephone, "SMS", true, roles, createdAt, true, false);
    }

    public UserResponse(Long id, String nom, String prenom, String email, String telephone,
                        String preferenceNotification, Boolean notificationOptIn,
                        Set<String> roles, LocalDateTime createdAt) {
        this(id, nom, prenom, email, telephone, preferenceNotification, notificationOptIn, roles, createdAt, true, false);
    }

    public UserResponse(Long id, String nom, String prenom, String email, String telephone,
                        String preferenceNotification, Boolean notificationOptIn,
                        Set<String> roles, LocalDateTime createdAt, Boolean active, Boolean deleted) {
        this.id = id;
        this.nom = nom;
        this.prenom = prenom;
        this.email = email;
        this.telephone = telephone;
        this.preferenceNotification = preferenceNotification;
        this.notificationOptIn = notificationOptIn;
        this.roles = roles;
        this.createdAt = createdAt;
        this.active = active != null ? active : Boolean.TRUE;
        this.deleted = deleted != null ? deleted : Boolean.FALSE;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getPrenom() {
        return prenom;
    }

    public void setPrenom(String prenom) {
        this.prenom = prenom;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getTelephone() {
        return telephone;
    }

    public void setTelephone(String telephone) {
        this.telephone = telephone;
    }

    public String getPreferenceNotification() {
        return preferenceNotification;
    }

    public void setPreferenceNotification(String preferenceNotification) {
        this.preferenceNotification = preferenceNotification;
    }

    public Boolean getNotificationOptIn() {
        return notificationOptIn;
    }

    public void setNotificationOptIn(Boolean notificationOptIn) {
        this.notificationOptIn = notificationOptIn;
    }

    public String getPreferredLanguage() {
        return preferredLanguage;
    }

    public void setPreferredLanguage(String preferredLanguage) {
        this.preferredLanguage = preferredLanguage;
    }

    public Set<String> getRoles() {
        return roles;
    }

    public void setRoles(Set<String> roles) {
        this.roles = roles;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }

    public Boolean getDeleted() {
        return deleted;
    }

    public void setDeleted(Boolean deleted) {
        this.deleted = deleted;
    }

    // Record-like accessors
    public Long id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public String prenom() {
        return prenom;
    }

    public String email() {
        return email;
    }

    public String telephone() {
        return telephone;
    }

    public String preferredLanguage() {
        return preferredLanguage;
    }

    public Set<String> roles() {
        return roles;
    }

    public LocalDateTime createdAt() {
        return createdAt;
    }

    public String preferenceNotification() {
        return preferenceNotification;
    }

    public Boolean notificationOptIn() {
        return notificationOptIn;
    }

    public static UserResponseBuilder builder() {
        return new UserResponseBuilder();
    }

    public static class UserResponseBuilder {
        private Long id;
        private String nom;
        private String prenom;
        private String email;
        private String telephone;
        private String preferenceNotification;
        private Boolean notificationOptIn;
        private String preferredLanguage = "FR";
        private Set<String> roles;
        private LocalDateTime createdAt;
        private Boolean active = Boolean.TRUE;
        private Boolean deleted = Boolean.FALSE;

        public UserResponseBuilder id(Long id) {
            this.id = id;
            return this;
        }

        public UserResponseBuilder nom(String nom) {
            this.nom = nom;
            return this;
        }

        public UserResponseBuilder prenom(String prenom) {
            this.prenom = prenom;
            return this;
        }

        public UserResponseBuilder email(String email) {
            this.email = email;
            return this;
        }

        public UserResponseBuilder telephone(String telephone) {
            this.telephone = telephone;
            return this;
        }

        public UserResponseBuilder preferenceNotification(String preferenceNotification) {
            this.preferenceNotification = preferenceNotification;
            return this;
        }

        public UserResponseBuilder notificationOptIn(Boolean notificationOptIn) {
            this.notificationOptIn = notificationOptIn;
            return this;
        }

        public UserResponseBuilder preferredLanguage(String preferredLanguage) {
            this.preferredLanguage = preferredLanguage;
            return this;
        }

        public UserResponseBuilder roles(Set<String> roles) {
            this.roles = roles;
            return this;
        }

        public UserResponseBuilder createdAt(LocalDateTime createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public UserResponseBuilder active(Boolean active) {
            this.active = active;
            return this;
        }

        public UserResponseBuilder deleted(Boolean deleted) {
            this.deleted = deleted;
            return this;
        }

        public UserResponse build() {
            UserResponse response = new UserResponse(id, nom, prenom, email, telephone, preferenceNotification, notificationOptIn, roles, createdAt, active, deleted);
            response.setPreferredLanguage(preferredLanguage);
            return response;
        }
    }
}
