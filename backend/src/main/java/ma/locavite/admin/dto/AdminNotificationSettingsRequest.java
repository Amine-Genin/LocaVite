package ma.locavite.admin.dto;

import jakarta.validation.constraints.NotNull;

public record AdminNotificationSettingsRequest(
        @NotNull Boolean emailEnabled,
        @NotNull Boolean smsEnabled
) {
}
