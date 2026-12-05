package ma.locavite.admin.dto;

import ma.locavite.admin.domain.AdminNotificationSettings;

public record AdminNotificationSettingsResponse(boolean emailEnabled, boolean smsEnabled) {
    public static AdminNotificationSettingsResponse defaults() {
        return new AdminNotificationSettingsResponse(true, true);
    }

    public static AdminNotificationSettingsResponse from(AdminNotificationSettings settings) {
        return new AdminNotificationSettingsResponse(settings.isEmailEnabled(), settings.isSmsEnabled());
    }
}
