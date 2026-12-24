package com.yoke.gainful.server.db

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
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val updatedAt = datetime("updated_at").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)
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
