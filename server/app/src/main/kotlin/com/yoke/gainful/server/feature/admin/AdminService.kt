package com.yoke.gainful.server.feature.admin

import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.server.infra.database.AdminAuditLogs
import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.database.SyncOutbox
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.ConflictException
import com.yoke.gainful.server.infra.http.NotFoundException
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.sync.SessionRevokeReason
import com.yoke.gainful.server.sync.SyncHintRecorder
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.exists
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.uuid.Uuid

data class AdminPageRequest(
    val page: Int = DEFAULT_PAGE,
    val pageSize: Int = DEFAULT_PAGE_SIZE,
) {
    init {
        if (page < 1) throw ValidationException("page must be at least 1")
        if (pageSize !in 1..MAX_PAGE_SIZE) {
            throw ValidationException("pageSize must be between 1 and $MAX_PAGE_SIZE")
        }
    }

    companion object {
        const val DEFAULT_PAGE = 1
        const val DEFAULT_PAGE_SIZE = 20
        const val MAX_PAGE_SIZE = 50
    }
}

data class AdminUserFilters(
    val q: String? = null,
    val verified: String = "all",
    val active: String = "all",
)

data class AdminSessionFilters(
    val q: String? = null,
    val status: String = "all",
    val platform: String = "all",
)

data class AdminEmailFilters(
    val q: String? = null,
    val status: String = "all",
)

data class AdminAuditFilters(
    val q: String? = null,
    val category: String = "all",
    val action: String? = null,
)

class AdminService(
    private val adminAuditService: AdminAuditService,
    private val syncHints: SyncHintRecorder,
    private val systemInfo: AdminSystemInfo,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    fun overview(): AdminOverviewResponse =
        transaction {
            val now = clock()
            val tz = systemZone()
            val today = now.toLocalDateTime(tz).date
            val todayStartLocal = today.atStartOfDayIn(tz).toLocalDateTime(tz)
            val nowUtc = now.toLocalDateTime(TimeZone.UTC)
            val soonUtc = (now + 24.hours).toLocalDateTime(TimeZone.UTC)

            val totalUsers = Users.selectAll().count()
            val verifiedUsers = Users.selectAll().where { Users.emailVerifiedAt.isNotNull() }.count()
            val usersToday = Users.selectAll().where { Users.createdAt greaterEq todayStartLocal }.count()
            val activeSessions = UserSessions.selectAll().where { activeSessionCondition(nowUtc) }.count()
            val expiringSessions =
                UserSessions.selectAll().where {
                    activeSessionCondition(nowUtc) and (UserSessions.expiresAt lessEq soonUtc)
                }.count()
            val activeTransactions = Transactions.selectAll().where { Transactions.deletedAt.isNull() }.count()
            val deletedTransactions = Transactions.selectAll().where { Transactions.deletedAt.isNotNull() }.count()
            val transactionsToday =
                Transactions.selectAll().where {
                    Transactions.deletedAt.isNull() and (Transactions.tradeDate greaterEq todayStartLocal)
                }.count()
            val pendingEmails = EmailOutbox.selectAll().where { EmailOutbox.status eq STATUS_PENDING }.count()
            val failedEmails = EmailOutbox.selectAll().where { EmailOutbox.status eq STATUS_FAILED }.count()
            val syncCutoff = (now - 24.hours).toLocalDateTime(tz)
            val syncWrites24h = SyncOutbox.selectAll().where { SyncOutbox.createdAt greaterEq syncCutoff }.count()

            val trendStartDate = today.minus(TREND_DAYS - 1, DateTimeUnit.DAY)
            val trendStartLocal = trendStartDate.atStartOfDayIn(tz).toLocalDateTime(tz)
            val createdDates =
                Users
                    .select(Users.createdAt)
                    .where { Users.createdAt greaterEq trendStartLocal }
                    .map { it[Users.createdAt].date }
            val dateCounts = createdDates.groupingBy { it }.eachCount()
            val trend =
                (0 until TREND_DAYS).map { offset ->
                    val date = trendStartDate.plus(offset, DateTimeUnit.DAY)
                    AdminTrendPoint(date = date.toString(), count = (dateCounts[date] ?: 0).toLong())
                }

            val platformCountExpr = UserSessions.id.count()
            val platformCounts =
                UserSessions
                    .select(UserSessions.devicePlatform, platformCountExpr)
                    .where { activeSessionCondition(nowUtc) }
                    .groupBy(UserSessions.devicePlatform)
                    .map { it[UserSessions.devicePlatform] to it[platformCountExpr] }
            val groupedPlatforms = mutableMapOf<String, Long>()
            platformCounts.forEach { (platform, count) ->
                val group = platformGroup(platform)
                groupedPlatforms[group] = (groupedPlatforms[group] ?: 0L) + count
            }
            val deviceBreakdown =
                PLATFORM_ORDER.mapNotNull { group ->
                    groupedPlatforms[group]?.takeIf { it > 0 }?.let { AdminDeviceShare(group, it) }
                }

            AdminOverviewResponse(
                counts =
                    AdminCounts(
                        totalUsers = totalUsers,
                        verifiedUsers = verifiedUsers,
                        usersToday = usersToday,
                        activeSessions = activeSessions,
                        expiringSessions = expiringSessions,
                        activeTransactions = activeTransactions,
                        deletedTransactions = deletedTransactions,
                        transactionsToday = transactionsToday,
                        pendingEmails = pendingEmails,
                        failedEmails = failedEmails,
                    ),
                registrationTrend = trend,
                deviceBreakdown = deviceBreakdown,
                recentAudit = queryAuditEntries(limit = 5),
                syncPushEnabled = systemInfo.syncPushEnabled,
                syncOutboxWrites24h = syncWrites24h,
                generatedAt = now.toEpochMilliseconds(),
            )
        }

    fun listUsers(
        filters: AdminUserFilters,
        paging: AdminPageRequest,
    ): AdminPage<AdminUserSummary> =
        transaction {
            val tz = systemZone()
            val now = clock()
            val nowUtc = now.toLocalDateTime(TimeZone.UTC)
            val q = queryText(filters.q)
            val conditions = mutableListOf<Op<Boolean>>()

            if (q != null) {
                val lower = q.lowercase()
                val userConditions = mutableListOf<Op<Boolean>>()
                userConditions += Users.usernameNormalized like "${likeSafe(lower)}%"
                userConditions += Users.nickname like "%${likeSafe(q)}%"
                val normalizedEmail = AccountRules.normalizeEmail(q)
                if (normalizedEmail.isNotEmpty()) {
                    userConditions += Users.emailNormalized eq normalizedEmail
                }
                parseUuid(q)?.let { userConditions += Users.id eq it }
                conditions += userConditions.reduce { acc, op -> acc or op }
            }
            when (filters.verified) {
                "all" -> Unit
                "verified" -> conditions += Users.emailVerifiedAt.isNotNull()
                "unverified" -> conditions += Users.emailVerifiedAt.isNull()
                else -> throw ValidationException("verified must be one of all, verified, unverified")
            }
            when (filters.active) {
                "all" -> {
                    Unit
                }

                "24h", "7d", "30d" -> {
                    val cutoff =
                        when (filters.active) {
                            "24h" -> now - 24.hours
                            "7d" -> now - 7.days
                            else -> now - 30.days
                        }
                    val cutoffLocal = cutoff.toLocalDateTime(tz)
                    conditions +=
                        exists(
                            UserSessions
                                .selectAll()
                                .where {
                                    (UserSessions.userId eq Users.id) and
                                        (UserSessions.lastActiveAt greaterEq cutoffLocal)
                                },
                        )
                }

                else -> {
                    throw ValidationException("active must be one of all, 24h, 7d, 30d")
                }
            }

            val condition = conditions.reduceOrNull { acc, op -> acc and op }
            val total = queryWithCondition(Users.selectAll(), condition).count()
            val effectivePaging = clampPaging(paging, total)
            val rows =
                pageQuery(queryWithCondition(Users.selectAll(), condition), effectivePaging)
                    .orderBy(Users.createdAt to SortOrder.DESC, Users.id to SortOrder.DESC)
                    .toList()
            val summaries = buildUserSummaries(rows, nowUtc, tz)
            pageOf(summaries, total, effectivePaging)
        }

    fun userDetail(
        actor: AdminIdentity,
        userId: Uuid,
        sourceIp: String?,
    ): AdminUserDetail =
        transaction {
            val tz = systemZone()
            val now = clock()
            val nowUtc = now.toLocalDateTime(TimeZone.UTC)
            val row =
                Users.selectAll().where { Users.id eq userId }.singleOrNull()
                    ?: throw NotFoundException("User not found")
            val summary = buildUserSummaries(listOf(row), nowUtc, tz).single()
            val activeSessions =
                UserSessions
                    .selectAll()
                    .where { (UserSessions.userId eq userId) and activeSessionCondition(nowUtc) }
                    .orderBy(UserSessions.lastActiveAt to SortOrder.DESC, UserSessions.id to SortOrder.DESC)
                    .map { sessionRow ->
                        toSessionSummary(
                            row = sessionRow,
                            username = summary.username,
                            nickname = summary.nickname,
                            actor = actor,
                            nowUtc = nowUtc,
                            tz = tz,
                        )
                    }
            val recentAudit =
                queryAuditEntries(
                    limit = 3,
                    condition =
                        (AdminAuditLogs.targetType eq "user") and
                            (AdminAuditLogs.targetId eq userId.toString()),
                )
            adminAuditService.recordInTransaction(
                actor = actor,
                action = ADMIN_ACTION_USER_VIEWED,
                targetType = "user",
                targetId = userId.toString(),
                reason = null,
                sourceIp = sourceIp,
            )
            AdminUserDetail(
                id = summary.id,
                username = summary.username,
                nickname = summary.nickname,
                emailMasked = summary.emailMasked,
                emailVerified = summary.emailVerified,
                createdAt = summary.createdAt,
                lastActiveAt = summary.lastActiveAt,
                transactionCount = summary.transactionCount,
                activeSessionCount = summary.activeSessionCount,
                emailVerifiedAt =
                    row[Users.emailVerifiedAt]
                        ?.toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE)
                        ?.toEpochMilliseconds(),
                passwordStrength = row[Users.passwordStrength],
                activeSessions = activeSessions,
                recentAudit = recentAudit,
            )
        }

    fun listSessions(
        actor: AdminIdentity,
        filters: AdminSessionFilters,
        paging: AdminPageRequest,
    ): AdminPage<AdminSessionSummary> =
        transaction {
            val tz = systemZone()
            val now = clock()
            val nowUtc = now.toLocalDateTime(TimeZone.UTC)
            val q = queryText(filters.q)
            val conditions = mutableListOf<Op<Boolean>>()

            when (filters.status) {
                "all" -> {
                    Unit
                }

                "active" -> {
                    conditions += activeSessionCondition(nowUtc)
                }

                "expired" -> {
                    conditions +=
                        (UserSessions.isRevoked eq false) and
                        (UserSessions.expiresAt.isNull() or (UserSessions.expiresAt lessEq nowUtc))
                }

                "revoked" -> {
                    conditions += (UserSessions.isRevoked eq true)
                }

                else -> {
                    throw ValidationException("status must be one of all, active, expired, revoked")
                }
            }
            when (filters.platform) {
                "all" -> {
                    Unit
                }

                "android" -> {
                    conditions += (UserSessions.devicePlatform eq "android")
                }

                "ios" -> {
                    conditions += (UserSessions.devicePlatform eq "ios")
                }

                "web" -> {
                    conditions += (UserSessions.devicePlatform eq "web")
                }

                "desktop" -> {
                    conditions += (UserSessions.devicePlatform inList DESKTOP_PLATFORMS)
                }

                "other" -> {
                    conditions +=
                        (
                            UserSessions.devicePlatform.isNull() or
                                (UserSessions.devicePlatform eq "other") or
                                (UserSessions.devicePlatform notInList KNOWN_PLATFORMS)
                        )
                }

                else -> {
                    throw ValidationException("platform must be one of all, android, ios, desktop, web, other")
                }
            }
            if (q != null) {
                val lower = q.lowercase()
                val safeLower = likeSafe(lower)
                val safeQ = likeSafe(q)
                val searchConditions = mutableListOf<Op<Boolean>>()
                val matchedUserIds =
                    Users
                        .select(Users.id)
                        .where {
                            (Users.usernameNormalized like "$safeLower%") or
                                (Users.nickname like "%$safeQ%")
                        }.limit(500)
                        .map { it[Users.id] }
                if (matchedUserIds.isNotEmpty()) {
                    searchConditions += (UserSessions.userId inList matchedUserIds)
                }
                parseUuid(q)?.let { uuid ->
                    searchConditions += (UserSessions.id eq uuid)
                    searchConditions += (UserSessions.userId eq uuid)
                }
                searchConditions +=
                    (UserSessions.deviceModel like "%$safeQ%") or
                    (UserSessions.deviceInfo like "%$safeQ%") or
                    (UserSessions.deviceOsVersion like "%$safeQ%") or
                    (UserSessions.deviceAppVersion like "%$safeQ%")
                conditions += searchConditions.reduce { acc, op -> acc or op }
            }

            val condition = conditions.reduceOrNull { acc, op -> acc and op }
            val total = queryWithCondition(UserSessions.selectAll(), condition).count()
            val effectivePaging = clampPaging(paging, total)
            val rows =
                pageQuery(queryWithCondition(UserSessions.selectAll(), condition), effectivePaging)
                    .orderBy(UserSessions.lastActiveAt to SortOrder.DESC, UserSessions.id to SortOrder.DESC)
                    .toList()
            val userIds = rows.map { it[UserSessions.userId] }.distinct()
            val users: Map<Uuid, ResultRow> =
                if (userIds.isEmpty()) {
                    emptyMap()
                } else {
                    Users.selectAll().where { Users.id inList userIds }.map { it[Users.id] to it }.toMap()
                }
            val items =
                rows.map { row ->
                    val userRow = users[row[UserSessions.userId]]
                    toSessionSummary(
                        row = row,
                        username = userRow?.get(Users.username) ?: "未知用户",
                        nickname = userRow?.get(Users.nickname),
                        actor = actor,
                        nowUtc = nowUtc,
                        tz = tz,
                    )
                }
            pageOf(items, total, effectivePaging)
        }

    fun revokeSession(
        actor: AdminIdentity,
        sessionId: Uuid,
        reasonRaw: String?,
        sourceIp: String?,
    ) {
        val reason = adminAuditService.requireReason(reasonRaw)
        transaction {
            val nowUtc = clock().toLocalDateTime(TimeZone.UTC)
            val row =
                UserSessions.selectAll().where { UserSessions.id eq sessionId }.singleOrNull()
                    ?: throw NotFoundException("Session not found")
            if (sessionId == actor.sessionId) {
                throw ConflictException("Cannot revoke the current session")
            }
            if (!isActiveSession(row, nowUtc)) {
                throw ConflictException("Session is not active")
            }
            val userId = row[UserSessions.userId]
            UserSessions.update({ UserSessions.id eq sessionId }) {
                it[isRevoked] = true
            }
            syncHints.recordSessionRevoked(userId, sessionId, SessionRevokeReason.USER_REVOKED)
            adminAuditService.recordInTransaction(
                actor = actor,
                action = ADMIN_ACTION_SESSION_REVOKED,
                targetType = "session",
                targetId = sessionId.toString(),
                reason = reason,
                sourceIp = sourceIp,
                metadata = "{\"userId\":\"${userId}\"}",
            )
        }
    }

    fun revokeAllUserSessions(
        actor: AdminIdentity,
        targetUserId: Uuid,
        reasonRaw: String?,
        sourceIp: String?,
    ): AdminRevokeAllResponse {
        val reason = adminAuditService.requireReason(reasonRaw)
        return transaction {
            val nowUtc = clock().toLocalDateTime(TimeZone.UTC)
            if (Users.selectAll().where { Users.id eq targetUserId }.singleOrNull() == null) {
                throw NotFoundException("User not found")
            }
            val conditions =
                (UserSessions.userId eq targetUserId) and
                    (UserSessions.isRevoked eq false) and
                    (UserSessions.expiresAt greater nowUtc)
            val activeIds = UserSessions.select(UserSessions.id).where { conditions }.map { it[UserSessions.id] }
            val revokedIds =
                if (targetUserId == actor.userId) {
                    activeIds.filterNot { it == actor.sessionId }
                } else {
                    activeIds
                }
            if (revokedIds.isNotEmpty()) {
                UserSessions.update({ (UserSessions.id inList revokedIds) and (UserSessions.isRevoked eq false) }) {
                    it[isRevoked] = true
                }
                revokedIds.forEach { sessionId ->
                    syncHints.recordSessionRevoked(targetUserId, sessionId, SessionRevokeReason.USER_REVOKED)
                }
            }
            adminAuditService.recordInTransaction(
                actor = actor,
                action = ADMIN_ACTION_USER_SESSIONS_REVOKED,
                targetType = "user",
                targetId = targetUserId.toString(),
                reason = reason,
                sourceIp = sourceIp,
                metadata = "{\"revokedCount\":${revokedIds.size}}",
            )
            AdminRevokeAllResponse(revokedCount = revokedIds.size)
        }
    }

    fun transactionSummary(): AdminTransactionSummary =
        transaction {
            val tz = systemZone()
            val todayStartLocal = clock().toLocalDateTime(tz).date.atStartOfDayIn(tz).toLocalDateTime(tz)
            val activeCondition = Transactions.deletedAt.isNull()
            val activeCount = Transactions.selectAll().where { activeCondition }.count()
            val deletedCount = Transactions.selectAll().where { Transactions.deletedAt.isNotNull() }.count()
            val todayCount =
                Transactions.selectAll().where { activeCondition and (Transactions.tradeDate greaterEq todayStartLocal) }
                    .count()

            val countExpr = Transactions.id.count()
            val assetRows =
                Transactions
                    .select(Transactions.assetCode, Transactions.assetName, countExpr)
                    .where { activeCondition }
                    .groupBy(Transactions.assetCode, Transactions.assetName)
                    .toList()
            val mergedAssets = mutableMapOf<String, AdminAssetCount>()
            assetRows.forEach { row ->
                val code = row[Transactions.assetCode]
                val name = row[Transactions.assetName]
                val count = row[countExpr]
                val existing = mergedAssets[code]
                mergedAssets[code] =
                    AdminAssetCount(
                        assetCode = code,
                        assetName = existing?.assetName ?: name,
                        count = (existing?.count ?: 0L) + count,
                    )
            }
            val topAssets =
                mergedAssets.values
                    .sortedWith(compareByDescending<AdminAssetCount> { it.count }.thenBy { it.assetCode })
                    .take(8)
            val typeRows =
                Transactions
                    .select(Transactions.type, countExpr)
                    .where { activeCondition }
                    .groupBy(Transactions.type)
                    .toList()
                    .associate { it[Transactions.type] to it[countExpr] }
            val typeDistribution =
                listOf(0, 1, 2).map { type -> AdminTypeCount(type = type, count = typeRows[type] ?: 0L) }

            AdminTransactionSummary(
                activeCount = activeCount,
                deletedCount = deletedCount,
                todayCount = todayCount,
                assetCount = mergedAssets.size.toLong(),
                topAssets = topAssets,
                typeDistribution = typeDistribution,
            )
        }

    fun listEmailOutbox(
        filters: AdminEmailFilters,
        paging: AdminPageRequest,
    ): AdminPage<AdminEmailOutboxEntry> =
        transaction {
            val conditions = mutableListOf<Op<Boolean>>()
            when (filters.status.lowercase()) {
                "all" -> Unit
                "pending" -> conditions += (EmailOutbox.status eq STATUS_PENDING)
                "sent" -> conditions += (EmailOutbox.status eq STATUS_SENT)
                "failed" -> conditions += (EmailOutbox.status eq STATUS_FAILED)
                else -> throw ValidationException("status must be one of all, pending, sent, failed")
            }
            val q = queryText(filters.q)
            if (q != null) {
                val searchConditions = mutableListOf<Op<Boolean>>()
                parseUuid(q)?.let { searchConditions += (EmailOutbox.id eq it) }
                searchConditions += (EmailOutbox.template like "%${likeSafe(q.uppercase())}%")
                conditions += searchConditions.reduce { acc, op -> acc or op }
            }
            val condition = conditions.reduceOrNull { acc, op -> acc and op }
            val total = queryWithCondition(EmailOutbox.selectAll(), condition).count()
            val effectivePaging = clampPaging(paging, total)
            val items =
                pageQuery(queryWithCondition(EmailOutbox.selectAll(), condition), effectivePaging)
                    .orderBy(EmailOutbox.createdAt to SortOrder.DESC, EmailOutbox.id to SortOrder.DESC)
                    .map { row ->
                        AdminEmailOutboxEntry(
                            id = row[EmailOutbox.id].toString(),
                            toEmailMasked = AdminMasking.maskEmail(row[EmailOutbox.toEmail]),
                            template = row[EmailOutbox.template],
                            status = row[EmailOutbox.status].lowercase(),
                            attempts = row[EmailOutbox.attempts],
                            createdAt = row[EmailOutbox.createdAt].toEpochMillisUtc(),
                            sentAt = row[EmailOutbox.sentAt]?.toEpochMillisUtc(),
                            lastError = AdminMasking.sanitizeError(row[EmailOutbox.lastError]),
                        )
                    }
            pageOf(items, total, effectivePaging)
        }

    fun listAudit(
        filters: AdminAuditFilters,
        paging: AdminPageRequest,
    ): AdminPage<AdminAuditEntry> =
        transaction {
            val conditions = mutableListOf<Op<Boolean>>()
            when (filters.category.lowercase()) {
                "all" -> Unit
                "account" -> conditions += (AdminAuditLogs.action inList ACCOUNT_ACTIONS)
                "system" -> conditions += (AdminAuditLogs.action inList SYSTEM_ACTIONS)
                else -> throw ValidationException("category must be one of all, account, system")
            }
            queryText(filters.action)?.let { action -> conditions += (AdminAuditLogs.action eq action) }
            val q = queryText(filters.q)
            if (q != null) {
                val safeQ = likeSafe(q)
                val safeLower = likeSafe(q.lowercase())
                conditions +=
                    (AdminAuditLogs.action like "%$safeLower%") or
                    (AdminAuditLogs.actorUsername like "%$safeQ%") or
                    (AdminAuditLogs.targetId like "%$safeQ%") or
                    (AdminAuditLogs.reason like "%$safeQ%")
            }
            val condition = conditions.reduceOrNull { acc, op -> acc and op }
            val total = queryWithCondition(AdminAuditLogs.selectAll(), condition).count()
            val effectivePaging = clampPaging(paging, total)
            val items =
                pageQuery(queryWithCondition(AdminAuditLogs.selectAll(), condition), effectivePaging)
                    .orderBy(AdminAuditLogs.createdAt to SortOrder.DESC, AdminAuditLogs.id to SortOrder.DESC)
                    .map(::toAuditEntry)
            pageOf(items, total, effectivePaging)
        }

    fun system(): AdminSystemResponse =
        AdminSystemResponse(
            environment = systemInfo.environment,
            version = systemInfo.version,
            dbDriver = systemInfo.dbDriver,
            emailProvider = systemInfo.emailProvider,
            syncPushEnabled = systemInfo.syncPushEnabled,
            accessTtlSeconds = systemInfo.accessTtlSeconds,
            refreshTtlSeconds = systemInfo.refreshTtlSeconds,
            apiRateLimit = systemInfo.apiRateLimit,
            apiRateLimitWindowSeconds = systemInfo.apiRateLimitWindowSeconds,
            jsonBodyMaxBytes = systemInfo.jsonBodyMaxBytes,
            avatarMaxBytes = systemInfo.avatarMaxBytes,
        )

    private fun buildUserSummaries(
        rows: List<ResultRow>,
        nowUtc: LocalDateTime,
        tz: TimeZone,
    ): List<AdminUserSummary> {
        if (rows.isEmpty()) return emptyList()
        val ids = rows.map { it[Users.id] }
        val transactionCountExpr = Transactions.id.count()
        val transactionCounts =
            Transactions
                .select(Transactions.userId, transactionCountExpr)
                .where { (Transactions.userId inList ids) and Transactions.deletedAt.isNull() }
                .groupBy(Transactions.userId)
                .associate { it[Transactions.userId] to it[transactionCountExpr] }
        val sessionCountExpr = UserSessions.id.count()
        val sessionCounts =
            UserSessions
                .select(UserSessions.userId, sessionCountExpr)
                .where { (UserSessions.userId inList ids) and activeSessionCondition(nowUtc) }
                .groupBy(UserSessions.userId)
                .associate { it[UserSessions.userId] to it[sessionCountExpr] }
        val lastActiveExpr = UserSessions.lastActiveAt.max()
        val lastActive =
            UserSessions
                .select(UserSessions.userId, lastActiveExpr)
                .where { UserSessions.userId inList ids }
                .groupBy(UserSessions.userId)
                .associate { it[UserSessions.userId] to it[lastActiveExpr] }
        return rows.map { row ->
            val id = row[Users.id]
            AdminUserSummary(
                id = id.toString(),
                username = row[Users.username],
                nickname = row[Users.nickname],
                emailMasked = AdminMasking.maskEmail(row[Users.email]),
                emailVerified = row[Users.emailVerifiedAt] != null,
                createdAt = row[Users.createdAt].toEpochMillis(tz),
                lastActiveAt = lastActive[id]?.toEpochMillis(tz),
                transactionCount = transactionCounts[id] ?: 0L,
                activeSessionCount = sessionCounts[id] ?: 0L,
            )
        }
    }

    private fun toSessionSummary(
        row: ResultRow,
        username: String,
        nickname: String?,
        actor: AdminIdentity,
        nowUtc: LocalDateTime,
        tz: TimeZone,
    ): AdminSessionSummary {
        val sessionId = row[UserSessions.id]
        val status =
            when {
                row[UserSessions.isRevoked] -> "revoked"
                row[UserSessions.expiresAt] == null || row[UserSessions.expiresAt]!! <= nowUtc -> "expired"
                else -> "active"
            }
        val deviceParts =
            listOfNotNull(
                cleanLabel(row[UserSessions.deviceModel]),
                cleanLabel(row[UserSessions.deviceOsVersion]),
                cleanLabel(row[UserSessions.deviceAppVersion]),
            )
        val deviceLabel =
            deviceParts.joinToString(" · ").ifEmpty {
                cleanLabel(row[UserSessions.deviceInfo]) ?: "未知设备"
            }
        return AdminSessionSummary(
            id = sessionId.toString(),
            userId = row[UserSessions.userId].toString(),
            username = username,
            nickname = nickname,
            deviceLabel = deviceLabel,
            platformGroup = platformGroup(row[UserSessions.devicePlatform]),
            ipMasked = AdminMasking.maskIp(row[UserSessions.ipAddress]),
            createdAt = row[UserSessions.createdAt].toEpochMillis(tz),
            lastActiveAt = row[UserSessions.lastActiveAt].toEpochMillis(tz),
            expiresAt = row[UserSessions.expiresAt]?.toEpochMillisUtc(),
            status = status,
            isCurrent = sessionId == actor.sessionId,
        )
    }

    private fun queryAuditEntries(
        limit: Int,
        condition: Op<Boolean>? = null,
    ): List<AdminAuditEntry> {
        var query = AdminAuditLogs.selectAll()
        if (condition != null) {
            query = query.where { condition }
        }
        return query
            .orderBy(AdminAuditLogs.createdAt to SortOrder.DESC, AdminAuditLogs.id to SortOrder.DESC)
            .limit(limit)
            .map(::toAuditEntry)
    }

    private fun toAuditEntry(row: ResultRow): AdminAuditEntry =
        AdminAuditEntry(
            id = row[AdminAuditLogs.id],
            action = row[AdminAuditLogs.action],
            targetType = row[AdminAuditLogs.targetType],
            targetId = row[AdminAuditLogs.targetId],
            reason = row[AdminAuditLogs.reason],
            actorUsername = row[AdminAuditLogs.actorUsername],
            sourceIpMasked = AdminMasking.maskIp(row[AdminAuditLogs.sourceIp]),
            createdAt = row[AdminAuditLogs.createdAt].toEpochMillisUtc(),
            metadata = row[AdminAuditLogs.metadata],
        )

    private fun queryWithCondition(
        query: Query,
        condition: Op<Boolean>?,
    ): Query = if (condition == null) query else query.where { condition }

    private fun totalPages(
        total: Long,
        pageSize: Int,
    ): Int = if (total == 0L) 1 else ((total + pageSize - 1) / pageSize).toInt()

    private fun clampPaging(
        paging: AdminPageRequest,
        total: Long,
    ): AdminPageRequest {
        val lastPage = totalPages(total, paging.pageSize)
        return if (paging.page <= lastPage) paging else paging.copy(page = lastPage)
    }

    private fun pageQuery(
        query: Query,
        paging: AdminPageRequest,
    ): Query =
        query
            .limit(paging.pageSize)
            .offset((paging.page - 1).toLong() * paging.pageSize)

    private fun <T> pageOf(
        items: List<T>,
        total: Long,
        paging: AdminPageRequest,
    ): AdminPage<T> =
        AdminPage(
            items = items,
            page = paging.page,
            pageSize = paging.pageSize,
            total = total,
            totalPages = totalPages(total, paging.pageSize),
        )

    private fun activeSessionCondition(nowUtc: LocalDateTime): Op<Boolean> =
        (UserSessions.isRevoked eq false) and
            UserSessions.expiresAt.isNotNull() and
            (UserSessions.expiresAt greater nowUtc)

    private fun isActiveSession(
        row: ResultRow,
        nowUtc: LocalDateTime,
    ): Boolean {
        val expiresAt = row[UserSessions.expiresAt] ?: return false
        return !row[UserSessions.isRevoked] && expiresAt > nowUtc
    }

    private fun platformGroup(raw: String?): String =
        when (raw) {
            "android" -> "android"
            "ios" -> "ios"
            "web" -> "web"
            "macos", "windows", "linux" -> "desktop"
            else -> "other"
        }

    private fun cleanLabel(raw: String?): String? =
        raw
            ?.filterNot { it.isISOControl() }
            ?.trim()
            ?.take(80)
            ?.takeIf { it.isNotEmpty() }

    private fun queryText(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotEmpty() }?.take(100)

    private fun likeSafe(value: String): String =
        value.filterNot { it == '%' || it == '_' || it == '\\' }

    private fun parseUuid(value: String): Uuid? = runCatching { Uuid.parse(value) }.getOrNull()

    private fun systemZone(): TimeZone = TimeZoneContext.System.currentTimeZone()

    private fun LocalDateTime.toEpochMillis(zone: TimeZone): Long =
        toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

    private fun LocalDateTime.toEpochMillisUtc(): Long =
        toEpochMillis(TimeZone.UTC)

    private companion object {
        const val TREND_DAYS = 14
        const val STATUS_PENDING = "PENDING"
        const val STATUS_SENT = "SENT"
        const val STATUS_FAILED = "FAILED"
        val PLATFORM_ORDER = listOf("android", "ios", "desktop", "web", "other")
        val DESKTOP_PLATFORMS = listOf("macos", "windows", "linux")
        val KNOWN_PLATFORMS = listOf("android", "ios", "macos", "windows", "linux", "web", "other")
        val ACCOUNT_ACTIONS =
            listOf(
                ADMIN_ACTION_USER_VIEWED,
                ADMIN_ACTION_SESSION_REVOKED,
                ADMIN_ACTION_USER_SESSIONS_REVOKED,
            )
        val SYSTEM_ACTIONS = listOf(ADMIN_ACTION_LOGIN, ADMIN_ACTION_LOGOUT)
    }
}
