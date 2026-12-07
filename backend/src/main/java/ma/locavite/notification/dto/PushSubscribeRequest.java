package ma.locavite.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PushSubscribeRequest(
        @NotBlank(message = "L'endpoint push est obligatoire")
        @Size(max = 2048)
        String endpoint,

        @Size(max = 512)
        String p256dh,

        @Size(max = 512)
        String auth,

        Keys keys
) {
    public record Keys(
            @Size(max = 512) String p256dh,
            @Size(max = 512) String auth
    ) {}

    public String resolvedP256dh() {
        if (p256dh != null && !p256dh.isBlank()) {
            return p256dh.trim();
        }
        return keys != null && keys.p256dh() != null ? keys.p256dh().trim() : null;
    }

    public String resolvedAuth() {
        if (auth != null && !auth.isBlank()) {
            return auth.trim();
        }
        return keys != null && keys.auth() != null ? keys.auth().trim() : null;
    }
}
