package com.yoke.gainful.data.account

import androidx.datastore.core.DataStore
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.dao.LegacyAccountMigrationDao
import com.yoke.gainful.model.AccountSettings
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.AccountSettingsProto
import com.yoke.gainful.proto.AppSettingsProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.ImportStateProto
import com.yoke.gainful.proto.LegacyAccountMigrationProto
import com.yoke.gainful.proto.LocalAccountProto
import com.yoke.gainful.proto.MigrationStateProto
import com.yoke.gainful.proto.SyncStateProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.first
import kotlin.time.Clock

sealed interface LegacyAccountMigrationResult {
    data class Migrated(val ownerAccountId: String) : LegacyAccountMigrationResult

    /** The legacy data had no reliable owner or conflicted with the target; it was removed. */
    data object Discarded : LegacyAccountMigrationResult

    data object NothingToMigrate : LegacyAccountMigrationResult
}

private class LegacyMigrationConflictException : IllegalStateException()

/**
 * Moves the single-account v9 data to its resolved account.
 *
 * The legacy owner is only [GainfulDataProto.account_state].last_user_id. Profile data is used
 * solely to detect a conflict, never as a fallback owner. If the owner is missing, conflicts with
 * the cached profile, or the destination already has account data, the old business data is
 * discarded instead of entering a recovery/merge flow.
 *
 * Room rows are moved/deleted first; the DataStore fields are then moved/cleared atomically.
 * The legacy ownership fields (`account_state`, `user_profile`) are preserved as a compatibility
 * mirror for the still-existing profile-refresh path.
 */
class LegacyAccountDataMigrator(
    private val dataStore: DataStore<GainfulDataProto>,
    private val legacyMigrationDao: LegacyAccountMigrationDao,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    suspend fun migrate(): LegacyAccountMigrationResult {
        val initial = dataStore.data.first()
        val owner = initial.account_state?.last_user_id?.ifEmpty { null }
        val profileId = initial.user_profile?.id?.ifEmpty { null }
        val hasLegacyData = initial.hasLegacyAccountData()
        if (!hasLegacyData) return LegacyAccountMigrationResult.NothingToMigrate

        val ownerConflict = owner != null && profileId != null && owner != profileId
        if (owner == null || ownerConflict) {
            discardLegacyData()
            return LegacyAccountMigrationResult.Discarded
        }

        val targetHasData = initial.accounts[owner] != null
        val targetRoomHasData = legacyMigrationDao.hasAnyAccountData(owner)
        val legacyRoomHasData = legacyMigrationDao.hasAnyAccountData(LEGACY_ACCOUNT_ID)
        if (targetHasData || (targetRoomHasData && legacyRoomHasData)) {
            discardLegacyData()
            return LegacyAccountMigrationResult.Discarded
        }

        if (legacyRoomHasData) {
            val moved = legacyMigrationDao.moveAccountData(LEGACY_ACCOUNT_ID, owner)
            if (!moved) {
                discardLegacyData()
                return LegacyAccountMigrationResult.Discarded
            }
        }

        val timestamp = now()
        try {
            dataStore.updateData { root ->
                val rootHasLegacyData = root.hasLegacyAccountData()
                if (root.accounts[owner] != null && rootHasLegacyData) {
                    throw LegacyMigrationConflictException()
                }
                val accountData =
                    if (root.accounts[owner] == null && rootHasLegacyData) {
                        root.toAccountData()
                    } else {
                        root.accounts[owner]
                    }
                val localAccount = root.local_accounts[owner] ?: root.toLocalAccount(owner, timestamp)
                root.copy(
                    accounts =
                        if (accountData != null) {
                            root.accounts + (owner to accountData)
                        } else {
                            root.accounts
                        },
                    local_accounts = root.local_accounts + (owner to localAccount),
                ).clearLegacyBusinessFields().markCompleted(owner, timestamp)
            }
        } catch (_: LegacyMigrationConflictException) {
            discardLegacyData()
            return LegacyAccountMigrationResult.Discarded
        }

        return LegacyAccountMigrationResult.Migrated(owner)
    }

    private suspend fun discardLegacyData() {
        legacyMigrationDao.deleteAccountData(LEGACY_ACCOUNT_ID)
        val timestamp = now()
        dataStore.updateData { root ->
            root.clearLegacyBusinessFields().copy(
                legacy_migration =
                    LegacyAccountMigrationProto(
                        state = 1,
                        completed_at = timestamp,
                    ),
                account_data_schema_version = 1,
            )
        }
    }
}

private fun GainfulDataProto.clearLegacyBusinessFields(): GainfulDataProto =
    copy(
        app_settings = AppSettingsProto(),
        sync_state = SyncStateProto(),
        watchlist = WatchlistProto(),
        import_state = ImportStateProto(),
        migration_state = MigrationStateProto(),
    )

private fun GainfulDataProto.markCompleted(
    ownerAccountId: String,
    timestamp: Long,
): GainfulDataProto =
    copy(
        legacy_migration =
            LegacyAccountMigrationProto(
                state = 1,
                owner_account_id = ownerAccountId,
                completed_at = timestamp,
            ),
        account_data_schema_version = 1,
    )

private fun GainfulDataProto.hasLegacyAccountData(): Boolean =
    watchlist?.quote_ids?.isNotEmpty() == true ||
        app_settings?.hasLegacySettings() == true ||
        sync_state?.transaction_cursor?.isNotEmpty() == true ||
        sync_state?.transaction_cursor_user_id?.isNotEmpty() == true ||
        sync_state?.last_sync_at?.let { it > 0L } == true ||
        sync_state?.last_transaction_sync_time?.let { it > 0L } == true ||
        import_state?.last_import_at?.let { it > 0L } == true ||
        import_state?.last_import_file_name?.isNotEmpty() == true ||
        import_state?.last_import_count?.let { it > 0 } == true ||
        import_state?.last_import_skipped?.let { it > 0 } == true ||
        migration_state?.status?.let { it > 0 } == true ||
        migration_state?.owner_user_id?.isNotEmpty() == true

private fun AppSettingsProto.hasLegacySettings(): Boolean =
    refresh_minutes != 0 ||
        open_hour != null ||
        open_minute != null ||
        close_hour != null ||
        close_minute != null ||
        gain_loss_color_scheme != 0 ||
        last_export_at != 0L ||
        last_quote_refresh_at != 0L

private fun GainfulDataProto.toAccountData(): AccountDataProto =
    AccountDataProto(
        settings = app_settings.toAccountSettings(),
        watchlist = watchlist ?: WatchlistProto(),
        sync_state = sync_state ?: SyncStateProto(),
        import_state = import_state ?: ImportStateProto(),
        migration_state = migration_state ?: MigrationStateProto(),
    )

private fun GainfulDataProto.toLocalAccount(
    ownerAccountId: String,
    now: Long,
): LocalAccountProto {
    val profile = user_profile?.takeIf { it.id == ownerAccountId }
    val fallbackName = "Account ${ownerAccountId.take(8)}"
    return LocalAccountProto(
        username = profile?.username?.ifEmpty { null } ?: fallbackName,
        nickname = profile?.nickname.orEmpty(),
        avatar_url = profile?.avatar_url.orEmpty(),
        created_at = profile?.created_at?.takeIf { it > 0L } ?: now,
        last_used_at = now,
        state = 0,
    )
}

private fun AppSettingsProto?.toAccountSettings(): AccountSettingsProto {
    val defaults = AccountSettings()
    val config = this ?: AppSettingsProto()
    return AccountSettingsProto(
        refresh_minutes = config.refresh_minutes.ifZero { defaults.refreshMinutes },
        open_hour = config.open_hour ?: defaults.openHour,
        open_minute = config.open_minute ?: defaults.openMinute,
        close_hour = config.close_hour ?: defaults.closeHour,
        close_minute = config.close_minute ?: defaults.closeMinute,
        gain_loss_color_scheme =
            GainLossColorScheme.entries.getOrElse(config.gain_loss_color_scheme) {
                defaults.gainLossColorScheme
            }.ordinal,
        last_export_at = config.last_export_at,
        last_quote_refresh_at = config.last_quote_refresh_at,
    )
}

private fun Int.ifZero(default: () -> Int): Int = if (this == 0) default() else this
