package com.yoke.gainful.server.infra.database

import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.datetime.CurrentDateTime
import org.jetbrains.exposed.v1.datetime.datetime

object Users : Table("users") {
    val id = uuid("id").autoGenerate()
    val username = varchar("username", 50).uniqueIndex()
    val usernameNormalized = varchar("username_normalized", 200).uniqueIndex("users_username_normalized_unique")
    val email = varchar("email", 400).uniqueIndex()
    val emailNormalized = varchar("email_normalized", 400).uniqueIndex("users_email_normalized_unique")
    val passwordHash = varchar("password_hash", 255)
    val nickname = varchar("nickname", 50).nullable()
    val avatarUrl = varchar("avatar_url", 500).nullable()
    val emailVerifiedAt = datetime("email_verified_at").nullable()
    val passwordUpdatedAt = datetime("password_updated_at").nullable()
    val passwordStrength = varchar("password_strength", 16).nullable()
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val updatedAt = datetime("updated_at").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, createdAt)
    }
}

object Files : Table("files") {
    val id = uuid("id")
    val userId = reference("user_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val purpose = varchar("purpose", 32)
    val storageKey = varchar("storage_key", 255).uniqueIndex()
    val mimeType = varchar("mime_type", 64)
    val sizeBytes = long("size_bytes")
    val width = integer("width").nullable()
    val height = integer("height").nullable()
    val sha256 = varchar("sha256", 64)
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val supersededAt = datetime("superseded_at").nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, userId, purpose)
    }
}

object Transactions : Table("transactions") {
    val id = uuid("id")
    val userId = reference("user_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val assetCode = varchar("asset_code", 20)
    val assetName = varchar("asset_name", 100).nullable()
    val type = integer("type")
    val quantity = double("quantity")
    val price = double("price")
    val amount = double("amount")
    val tradeDate = datetime("trade_date")
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val updatedAt = datetime("updated_at").defaultExpression(CurrentDateTime)
    val deletedAt = datetime("deleted_at").nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, userId)
        index(false, tradeDate)
    }
}

object UserWatchlists : Table("user_watchlists") {
    val userId = reference("user_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val version = long("version").default(0)
    val items = text("items")
    val updatedAt = datetime("updated_at").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(userId)
}

object UserSessions : Table("user_sessions") {
    val id = uuid("id").autoGenerate()
    val userId = reference("user_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val deviceInfo = varchar("device_info", 500).nullable()
    val devicePlatform = varchar("device_platform", 16).nullable()
    val deviceModel = varchar("device_model", 64).nullable()
    val deviceOsVersion = varchar("device_os_version", 32).nullable()
    val deviceAppVersion = varchar("device_app_version", 32).nullable()
    val deviceInstallationId = uuid("device_installation_id").nullable()
    val ipAddress = varchar("ip_address", 45).nullable()
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val lastActiveAt = datetime("last_active_at").defaultExpression(CurrentDateTime)
    val isRevoked = bool("is_revoked").default(false)
    val expiresAt = datetime("expires_at").nullable()
    val refreshTokenVersion = integer("refresh_token_version").default(1)

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, userId)
        index(false, isRevoked, expiresAt)
    }
}

object LoginAttempts : Table("login_attempts") {
    val scope = varchar("scope", 32)
    val key = varchar("key", 255)
    val windowStartedAt = datetime("window_started_at")
    val failureCount = integer("failure_count")
    val lockedUntil = datetime("locked_until").nullable()

    override val primaryKey = PrimaryKey(scope, key)
}

object RegistrationIntents : Table("registration_intents") {
    val id = uuid("id")
    val username = varchar("username", 50)
    val usernameNormalized = varchar("username_normalized", 200)
    val emailNormalized = varchar("email_normalized", 400)
    val passwordHash = varchar("password_hash", 255)
    val passwordStrength = varchar("password_strength", 16)
    val expiresAt = datetime("expires_at")
    val consumedAt = datetime("consumed_at").nullable()
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val requestIp = varchar("request_ip", 45).nullable()
    val deviceInfo = varchar("device_info", 500).nullable()
    val devicePlatform = varchar("device_platform", 16).nullable()
    val deviceModel = varchar("device_model", 64).nullable()
    val deviceOsVersion = varchar("device_os_version", 32).nullable()
    val deviceAppVersion = varchar("device_app_version", 32).nullable()
    val deviceInstallationId = uuid("device_installation_id").nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, emailNormalized)
        index(false, usernameNormalized)
        index(false, expiresAt)
    }
}

object EmailVerificationChallenges : Table("email_verification_challenges") {
    val id = uuid("id")
    val purpose = varchar("purpose", 32)
    val userId = reference("user_id", Users.id, onDelete = ReferenceOption.CASCADE).nullable()
    val registrationIntentId =
        reference("registration_intent_id", RegistrationIntents.id, onDelete = ReferenceOption.CASCADE).nullable()
    val targetEmailNormalized = varchar("target_email_normalized", 400)
    val newEmailNormalized = varchar("new_email_normalized", 400).nullable()
    val sessionId = uuid("session_id").nullable()
    val codeHash = varchar("code_hash", 128)
    val expiresAt = datetime("expires_at")
    val attempts = integer("attempts").default(0)
    val consumedAt = datetime("consumed_at").nullable()
    val invalidatedAt = datetime("invalidated_at").nullable()
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val lastSentAt = datetime("last_sent_at").defaultExpression(CurrentDateTime)
    val resendCount = integer("resend_count").default(0)
    val requestIp = varchar("request_ip", 45).nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, userId)
        index(false, registrationIntentId)
        index(false, targetEmailNormalized)
        index(false, purpose)
    }
}

object PasswordResetTickets : Table("password_reset_tickets") {
    val id = uuid("id")
    val userId = reference("user_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val challengeId =
        reference("challenge_id", EmailVerificationChallenges.id, onDelete = ReferenceOption.CASCADE)
    val expiresAt = datetime("expires_at")
    val consumedAt = datetime("consumed_at").nullable()
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, userId)
        index(false, challengeId)
    }
}

object EmailOutbox : Table("email_outbox") {
    val id = uuid("id")
    val toEmail = varchar("to_email", 400)
    val template = varchar("template", 64)
    val payload = text("payload")
    val status = varchar("status", 16).default("PENDING")
    val attempts = integer("attempts").default(0)
    val nextAttemptAt = datetime("next_attempt_at").defaultExpression(CurrentDateTime)
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val sentAt = datetime("sent_at").nullable()
    val lastError = varchar("last_error", 500).nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, status, nextAttemptAt)
        index(false, toEmail)
    }
}

object SyncOutbox : Table("sync_outbox") {
    val id = long("id").autoIncrement()
    val userId = reference("user_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val kind = varchar("kind", 32)
    val payload = text("payload")
    val originSessionId = uuid("origin_session_id").nullable()
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, createdAt)
        index(false, userId)
    }
}

object AdminAuditLogs : Table("admin_audit_logs") {
    val id = long("id").autoIncrement()
    val actorUserId = reference("actor_user_id", Users.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val actorUsername = varchar("actor_username", 50)
    val action = varchar("action", 64)
    val targetType = varchar("target_type", 32)
    val targetId = varchar("target_id", 64).nullable()
    val reason = varchar("reason", 500).nullable()
    val metadata = text("metadata").nullable()
    val sourceIp = varchar("source_ip", 45).nullable()
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, createdAt)
        index(false, actorUserId, createdAt)
        index(false, action, createdAt)
        index(false, targetType, targetId, createdAt)
    }
}
