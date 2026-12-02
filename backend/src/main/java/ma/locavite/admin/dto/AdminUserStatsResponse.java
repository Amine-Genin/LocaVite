package ma.locavite.admin.dto;

public record AdminUserStatsResponse(
        long totalUsers,
        long activeUsers,
        long inactiveUsers,
        long clientsCount,
        long agencesCount,
        long adminsCount,
        long pendingVerificationCount
) {}
