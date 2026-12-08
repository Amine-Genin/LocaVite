package ma.locavite.auth.domain;

import jakarta.persistence.*;
import ma.locavite.notification.domain.NotificationPreference;
import ma.locavite.reservation.domain.ContractLanguage;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

@Entity
@Table(name = "users")
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 100)
    private String prenom;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(nullable = false, length = 50)
    private String telephone;

    @Column(nullable = false, length = 255)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(name = "preference_notification", length = 30)
    private NotificationPreference preferenceNotification = NotificationPreference.SMS;

    @Column(name = "notification_opt_in")
    private Boolean notificationOptIn = Boolean.TRUE;

    @Column(name = "push_opt_out", nullable = false)
    private Boolean pushOptOut = Boolean.FALSE;

    @Column(name = "push_unread_count", nullable = false)
    private Integer pushUnreadCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_language", nullable = false, length = 2)
    private ContractLanguage preferredLanguage = ContractLanguage.FR;

    @Column(nullable = false)
    private Boolean active = Boolean.TRUE;

    @Column(nullable = false)
    private Boolean deleted = Boolean.FALSE;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
        name = "user_roles",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private Set<Role> roles = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public User() {
    }

    public User(Long id, String nom, String prenom, String email, String telephone, String password, Set<Role> roles, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this(id, nom, prenom, email, telephone, password, roles, NotificationPreference.SMS, Boolean.TRUE, createdAt, updatedAt);
    }

    public User(Long id, String nom, String prenom, String email, String telephone, String password, Set<Role> roles,
                NotificationPreference preferenceNotification, Boolean notificationOptIn,
                LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.nom = nom;
        this.prenom = prenom;
        this.email = email;
        this.telephone = telephone;
        this.password = password;
        this.roles = roles != null ? roles : new HashSet<>();
        this.preferenceNotification = preferenceNotification != null ? preferenceNotification : NotificationPreference.SMS;
        this.notificationOptIn = notificationOptIn != null ? notificationOptIn : Boolean.TRUE;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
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

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Set<Role> getRoles() {
        return roles;
    }

    public void setRoles(Set<Role> roles) {
        this.roles = roles != null ? roles : new HashSet<>();
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public NotificationPreference getPreferenceNotification() {
        return preferenceNotification != null ? preferenceNotification : NotificationPreference.SMS;
    }

    public void setPreferenceNotification(NotificationPreference preferenceNotification) {
        this.preferenceNotification = preferenceNotification != null ? preferenceNotification : NotificationPreference.SMS;
    }

    public void setPreferenceNotification(String pref) {
        this.preferenceNotification = NotificationPreference.from(pref);
    }

    public Boolean getNotificationOptIn() {
        return notificationOptIn != null ? notificationOptIn : Boolean.TRUE;
    }

    public void setNotificationOptIn(Boolean notificationOptIn) {
        this.notificationOptIn = notificationOptIn != null ? notificationOptIn : Boolean.TRUE;
    }

    public Boolean getPushOptOut() {
        return pushOptOut != null ? pushOptOut : Boolean.FALSE;
    }

    public void setPushOptOut(Boolean pushOptOut) {
        this.pushOptOut = pushOptOut != null ? pushOptOut : Boolean.FALSE;
    }

    public Integer getPushUnreadCount() {
        return pushUnreadCount != null ? pushUnreadCount : 0;
    }

    public void setPushUnreadCount(Integer pushUnreadCount) {
        this.pushUnreadCount = pushUnreadCount != null && pushUnreadCount >= 0 ? pushUnreadCount : 0;
    }

    public ContractLanguage getPreferredLanguage() {
        return preferredLanguage != null ? preferredLanguage : ContractLanguage.FR;
    }

    public void setPreferredLanguage(ContractLanguage preferredLanguage) {
        this.preferredLanguage = preferredLanguage != null ? preferredLanguage : ContractLanguage.FR;
    }

    public Boolean getActive() {
        return active != null ? active : Boolean.TRUE;
    }

    public void setActive(Boolean active) {
        this.active = active != null ? active : Boolean.TRUE;
    }

    public Boolean getDeleted() {
        return deleted != null ? deleted : Boolean.FALSE;
    }

    public void setDeleted(Boolean deleted) {
        this.deleted = deleted != null ? deleted : Boolean.FALSE;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(LocalDateTime lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public boolean isNotificationOptedIn() {
        return Boolean.TRUE.equals(this.notificationOptIn)
                && this.preferenceNotification != null
                && this.preferenceNotification != NotificationPreference.NONE;
    }

    public void optOutNotifications() {
        this.notificationOptIn = false;
        this.preferenceNotification = NotificationPreference.NONE;
    }

    public void optInNotifications(NotificationPreference preference) {
        this.notificationOptIn = true;
        this.preferenceNotification = (preference != null && preference != NotificationPreference.NONE)
                ? preference : NotificationPreference.SMS;
    }

    public static UserBuilder builder() {
        return new UserBuilder();
    }

    public static class UserBuilder {
        private Long id;
        private String nom;
        private String prenom;
        private String email;
        private String telephone;
        private String password;
        private Set<Role> roles = new HashSet<>();
        private NotificationPreference preferenceNotification = NotificationPreference.SMS;
        private Boolean notificationOptIn = Boolean.TRUE;
        private ContractLanguage preferredLanguage = ContractLanguage.FR;
        private Boolean active = Boolean.TRUE;
        private Boolean deleted = Boolean.FALSE;
        private LocalDateTime deletedAt;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public UserBuilder id(Long id) {
            this.id = id;
            return this;
        }

        public UserBuilder nom(String nom) {
            this.nom = nom;
            return this;
        }

        public UserBuilder prenom(String prenom) {
            this.prenom = prenom;
            return this;
        }

        public UserBuilder email(String email) {
            this.email = email;
            return this;
        }

        public UserBuilder telephone(String telephone) {
            this.telephone = telephone;
            return this;
        }

        public UserBuilder password(String password) {
            this.password = password;
            return this;
        }

        public UserBuilder roles(Set<Role> roles) {
            this.roles = roles != null ? roles : new HashSet<>();
            return this;
        }

        public UserBuilder preferenceNotification(NotificationPreference preferenceNotification) {
            this.preferenceNotification = preferenceNotification;
            return this;
        }

        public UserBuilder preferenceNotification(String preferenceNotification) {
            this.preferenceNotification = NotificationPreference.from(preferenceNotification);
            return this;
        }

        public UserBuilder notificationOptIn(Boolean notificationOptIn) {
            this.notificationOptIn = notificationOptIn;
            return this;
        }

        public UserBuilder preferredLanguage(ContractLanguage preferredLanguage) {
            this.preferredLanguage = preferredLanguage;
            return this;
        }

        public UserBuilder active(Boolean active) {
            this.active = active;
            return this;
        }

        public UserBuilder deleted(Boolean deleted) {
            this.deleted = deleted;
            return this;
        }

        public UserBuilder deletedAt(LocalDateTime deletedAt) {
            this.deletedAt = deletedAt;
            return this;
        }

        public UserBuilder createdAt(LocalDateTime createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public UserBuilder updatedAt(LocalDateTime updatedAt) {
            this.updatedAt = updatedAt;
            return this;
        }

        public User build() {
            User user = new User(id, nom, prenom, email, telephone, password, roles, preferenceNotification, notificationOptIn, createdAt, updatedAt);
            user.setActive(active);
            user.setDeleted(deleted);
            user.setDeletedAt(deletedAt);
            user.setPreferredLanguage(preferredLanguage);
            return user;
        }
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (roles == null) {
            return Set.of();
        }
        return roles.stream()
                .map(r -> new SimpleGrantedAuthority(r.getName().startsWith("ROLE_") ? r.getName() : "ROLE_" + r.getName()))
                .collect(Collectors.toSet());
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return !Boolean.FALSE.equals(active) && !Boolean.TRUE.equals(deleted);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        User user = (User) o;
        return Objects.equals(id, user.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
