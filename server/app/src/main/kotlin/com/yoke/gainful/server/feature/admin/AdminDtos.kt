package com.yoke.gainful.server.feature.admin

import com.yoke.gainful.server.infra.config.AppConfig
import kotlinx.serialization.Serializable

@Serializable
data class AdminMeResponse(
    val id: String,
    val username: String,
    val nickname: String? = null,
    val emailMasked: String,
    val mode: String = "single_allowlist",
)

@Serializable
data class AdminPage<T>(
    val items: List<T>,
    val page: Int,
    val pageSize: Int,
    val total: Long,
    val totalPages: Int,
)

@Serializable
data class AdminCounts(
    val totalUsers: Long,
    val verifiedUsers: Long,
    val usersToday: Long,
    val activeSessions: Long,
    val expiringSessions: Long,
    val activeTransactions: Long,
    val deletedTransactions: Long,
    val transactionsToday: Long,
    val pendingEmails: Long,
    val failedEmails: Long,
)

@Serializable
data class AdminTrendPoint(
    val date: String,
    val count: Long,
)

@Serializable
data class AdminDeviceShare(
    val platform: String,
    val count: Long,
)

@Serializable
data class AdminOverviewResponse(
    val counts: AdminCounts,
    val registrationTrend: List<AdminTrendPoint>,
    val deviceBreakdown: List<AdminDeviceShare>,
    val recentAudit: List<AdminAuditEntry>,
    val syncPushEnabled: Boolean,
    val syncOutboxWrites24h: Long,
    val generatedAt: Long,
)

@Serializable
data class AdminUserSummary(
    val id: String,
    val username: String,
    val nickname: String? = null,
    val emailMasked: String,
    val emailVerified: Boolean,
    val createdAt: Long,
    val lastActiveAt: Long? = null,
    val transactionCount: Long,
    val activeSessionCount: Long,
)

@Serializable
data class AdminUserDetail(
    val id: String,
    val username: String,
    val nickname: String? = null,
    val emailMasked: String,
    val emailVerified: Boolean,
    val createdAt: Long,
    val lastActiveAt: Long? = null,
    val transactionCount: Long,
    val activeSessionCount: Long,
    val emailVerifiedAt: Long? = null,
    val passwordStrength: String? = null,
    val activeSessions: List<AdminSessionSummary> = emptyList(),
    val recentAudit: List<AdminAuditEntry> = emptyList(),
)

@Serializable
data class AdminSessionSummary(
    val id: String,
    val userId: String,
    val username: String,
    val nickname: String? = null,
    val deviceLabel: String,
    val platformGroup: String,
    val ipMasked: String? = null,
    val createdAt: Long,
    val lastActiveAt: Long,
    val expiresAt: Long? = null,
    val status: String,
    val isCurrent: Boolean = false,
)

@Serializable
data class AdminAssetCount(
    val assetCode: String,
    val assetName: String? = null,
    val count: Long,
)

@Serializable
data class AdminTypeCount(
    val type: Int,
    val count: Long,
)

@Serializable
data class AdminTransactionSummary(
    val activeCount: Long,
    val deletedCount: Long,
    val todayCount: Long,
    val assetCount: Long,
    val topAssets: List<AdminAssetCount>,
    val typeDistribution: List<AdminTypeCount>,
)

@Serializable
data class AdminEmailOutboxEntry(
    val id: String,
    val toEmailMasked: String,
    val template: String,
    val status: String,
    val attempts: Int,
    val createdAt: Long,
    val sentAt: Long? = null,
    val lastError: String? = null,
)

@Serializable
data class AdminAuditEntry(
    val id: Long,
    val action: String,
    val targetType: String,
    val targetId: String? = null,
    val reason: String? = null,
    val actorUsername: String,
    val sourceIpMasked: String? = null,
    val createdAt: Long,
    val metadata: String? = null,
)

@Serializable
data class AdminSystemResponse(
    val environment: String,
    val version: String,
    val dbDriver: String,
    val emailProvider: String,
    val syncPushEnabled: Boolean,
    val accessTtlSeconds: Long,
    val refreshTtlSeconds: Long,
    val apiRateLimit: Int? = null,
    val apiRateLimitWindowSeconds: Long? = null,
    val jsonBodyMaxBytes: Long,
    val avatarMaxBytes: Long,
    val adminMode: String = "single_allowlist",
)

@Serializable
data class AdminRevokeRequest(
    val reason: String? = null,
)

@Serializable
data class AdminRevokeAllResponse(
    val revokedCount: Int,
)

data class AdminSystemInfo(
    val environment: String,
    val version: String,
    val dbDriver: String,
    val emailProvider: String,
    val syncPushEnabled: Boolean,
    val accessTtlSeconds: Long,
    val refreshTtlSeconds: Long,
    val apiRateLimit: Int?,
    val apiRateLimitWindowSeconds: Long?,
    val jsonBodyMaxBytes: Long,
    val avatarMaxBytes: Long,
)

fun adminSystemInfo(config: AppConfig): AdminSystemInfo =
    AdminSystemInfo(
        environment = config.environment.name.lowercase(),
        version = config.version,
        dbDriver = config.database.driver,
        emailProvider = config.email.provider,
        syncPushEnabled = config.syncPushEnabled,
        accessTtlSeconds = config.jwt.expiresIn / 1_000,
        refreshTtlSeconds = config.jwt.refreshExpiresIn / 1_000,
        apiRateLimit = config.rateLimit.api.authenticated.limit,
        apiRateLimitWindowSeconds = config.rateLimit.api.authenticated.windowMillis / 1_000,
        jsonBodyMaxBytes = config.requestBody.jsonMaxBytes,
        avatarMaxBytes = config.upload.maxFileSizeBytes,
    )
