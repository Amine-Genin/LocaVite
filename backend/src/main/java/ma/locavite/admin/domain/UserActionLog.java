package ma.locavite.admin.domain;

import jakarta.persistence.*;
import ma.locavite.auth.domain.User;

import java.time.LocalDateTime;

@Entity
@Table(name = "user_action_logs")
public class UserActionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 100)
    private String action;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_id")
    private User admin;

    @Column(name = "timestamp", nullable = false, updatable = false)
    private LocalDateTime timestamp = LocalDateTime.now();

    @Column(nullable = false, columnDefinition = "TEXT")
    private String details = "{}";

    protected UserActionLog() {
    }

    public UserActionLog(User user, String action, User admin, String details) {
        this.user = user;
        this.action = action;
        this.admin = admin;
        this.details = details != null ? details : "{}";
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getAction() {
        return action;
    }

    public User getAdmin() {
        return admin;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public String getDetails() {
        return details;
    }
}
