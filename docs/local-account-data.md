# Local Account Data Isolation

Gainful can keep multiple accounts on one device while allowing only one active session. The
server remains per-user through the JWT `userId`; this document describes client-side storage
ownership, account lifecycle, and migration. The API contract is in
[api-contract.md](api-contract.md); security follow-ups are in [security.md](security.md).

## Model

- Account ownership is the server `userId`, never the username, nickname, or avatar.
- Only one account can be signed in at a time. Switching accounts keeps every account's data;
  logout clears the current account's business data but keeps its entry; account removal deletes
  the entry and its data.
- With no account signed in, the app uses a device-local profile with its own `__local__`
  scope. Device-local data is not merged into an account automatically; after a new account is
  registered, the app offers to copy guest transactions into it.
- Logout removes the current account's business data but keeps its local account entry. Session
  expiry clears authentication state but preserves all account data.
- Account data is isolated per account. Public market data and caches remain device-level.
- No SQLCipher, biometric lock, or app lock is implemented; OS sandboxing and device encryption
  are the baseline. Guest transactions can be copied into a newly registered account after
  explicit confirmation; unowned or conflicting legacy data is discarded rather than guessed.

## Storage ownership

| Data | Store | Owner | Notes |
|---|---|---|---|
| transactions | Room | Account | Keyed by `(account_id, id)` |
| sync_queue | Room | Account | All queue queries include `account_id` |
| pnl_cache | Room | Account | Keyed by `(account_id, date)` |
| transaction_migration_backup | Room | Account | Migration backup is account-scoped |
| account settings | DataStore `accounts[accountId].settings` | Account | Refresh interval, market hours, gain/loss colors, last export time |
| watchlist | DataStore `accounts[accountId].watchlist` | Account | Local ordered list |
| sync cursor / last sync | DataStore `accounts[accountId].sync_state` | Account | No global transaction cursor |
| import summary | DataStore `accounts[accountId].import_state` | Account | Import behavior belongs to the account |
| migration state | DataStore `accounts[accountId].migration_state` | Account | Transaction migration state |
| local account registry | DataStore device-level `local_accounts` | Device | Display snapshot, `lastUsedAt`, `removing` state; source for login suggestions and the switch sheet |
| active session marker | DataStore device-level `active_session` | Device | Only the current account; tokens stay in secure storage |
| device installation ID | DataStore device-level `device_state` | Device | Stable per installation |
| tokens | Keychain / Keystore / KSafe | Active session | Only the current account; staged tokens stay in memory |
| assets, quote snapshots, K-line cache | Room | Device | Shared market data |
| avatar cache | File cache `cache/accounts/<accountId>/avatar/` | Account | Local copy of the current avatar URL; rebuilt on refresh and removed with the account |
| Coil disk cache | File cache | Device | Rebuildable, keyed by URL; not account data |
| widget snapshot | Platform widget storage | Account, written only by the active session | Cleared or replaced when the active session changes |
| theme / language | DataStore device-level | Device | Current app is dark-only; language follows the system |

### Desktop storage

On desktop, Room and DataStore use the platform application-data directory rather than the
install directory or a temporary directory:

- macOS: `~/Library/Application Support/Gainful`
- Windows: `%LOCALAPPDATA%\Gainful`
- Linux: `${XDG_DATA_HOME:-~/.local/share}/gainful`

Older desktop builds stored `gainful.db` and `gainful.datastore_pb` in `java.io.tmpdir`. On the
first launch after this change, those files are copied into the application-data directory and
renamed with a `.migrated` suffix. Uninstalling the app does not remove the application-data
directory; use the in-app account/data controls to remove local account data. KSafe token
material remains in its own per-user location and is not moved by this migration.

## Lifecycle

`AccountSessionManager` coordinates entering, switching, logging out, removing, expiring, and
restoring accounts.

- Login and registration verification stage tokens in memory. On successful account entry, the
  session manager commits the verified session. Cancelling before commit requests revocation
  of the staged session without clearing the current account's data.
- Login suggestions and the account switch sheet both read the active entries in the local
  account registry. The legacy `recent_accounts` history is no longer read or written; entries
  that exist only in that legacy history are not migrated and reappear after the next successful
  login.
- **Startup with a marker:** `__local__` opens the device-local profile. For an account marker,
  the app looks up its active registry entry and restores the session using stored tokens and
  the registry's profile snapshot. If the entry is missing or inactive, or restoration fails,
  the app selects local mode without deleting account data.
- **Startup without a marker:** the app first tries legacy session restoration. If it recovers
  an account ID and a profile (from the session or the registry), it updates or creates the
  registry entry, writes the marker, and opens that account. Otherwise it selects local mode.
- Session expiry clears the token and marker and enters the expired state. It does not delete
  account data and does not switch accounts.
- Logout stops sync, removes the current account's business data, revokes the server session
  best-effort, clears the token and marker, and returns to local mode. The registry entry and
  local avatar cache stay.
- Removing an account logs it out if it is active. The app then marks
  the registry entry `removing`, clears the account's Room/DataStore data, deletes the local
  avatar cache, and deletes the registry entry.
- Switching stops and awaits the current sync, clears the old token and marker, commits the
  target token and marker, updates `lastUsedAt`, and starts target-account sync.

## Guest transaction import on registration

After a registration commits the new account, the success step checks the `__local__` scope for
transactions. If any exist, the user can choose to copy them into the new account.

- Confirming copies all guest transactions into the target account with fresh CREATE outbox
  entries; the guest scope and its transactions remain untouched.
- The import is registration-only. Existing-account login, account switching, guest watchlist,
  settings, deletion, and deduplication are not part of this flow.
- The target account must still be empty; a non-empty target is never overwritten.

## Legacy migration

Room schema v10 adds `account_id` to transactions, sync_queue, pnl_cache, and
transaction_migration_backup. Existing rows are assigned to the reserved owner `__legacy__`;
new code never writes that owner. DataStore moves account settings, watchlist, sync state,
import state, and migration state into `accounts[accountId]`, while the account registry and
active-session marker remain device-level.

At startup, Room migration runs first, then `LegacyAccountDataMigrator`, then session restore.
The migrator identifies the owner using only the old `last_user_id`:

- no owner, owner/profile conflict, or an already-populated target account -> discard the old
  business data;
- an explicit owner with no target data -> move the legacy rows and account state to that
  account;
- migration and discard are idempotent; there is no recovery or merge path for discarded data.

Public market data and Coil cache are not migrated per account and remain shared.

## Sync and background work

- Only the active account syncs. Switching and logging out stop and await its sync. Removing
  an inactive account does not log out the active account.
- Local writes bind the initiating account; network writes also bind the session. An old
  request cannot use a new account's token, and switching does not redirect in-flight writes.
- Widgets read an account/session snapshot and never open the account database. The snapshot is
  cleared or replaced on switch, logout, removal, or expiry.
- Without an active verified session, background tasks must not read any account data.

## Lifecycle limitations

- Removal is not atomic. If cleanup stops after marking the entry but before deleting it, the
  entry stays hidden as `removing`; startup does not retry cleanup. If the final registry
  deletion fails, removal returns `false` even though the account data has already been cleared.
- Both actions in the settings logout sheet clear the account's business data. Neither is a
  "sign out and keep data" action.

## Key files

- `core/data/src/commonMain/kotlin/com/yoke/gainful/data/account/`
  - `AccountSessionManager.kt`
  - `DefaultAccountDataManager.kt`
  - `LegacyAccountDataMigrator.kt`
  - `AccountDataScope.kt`
  - `GuestTransactionImporter.kt`
- `core/datastore/src/commonMain/kotlin/com/yoke/gainful/datastore/`
  - `AccountDataStore.kt`
  - `LocalAccountsDataSource.kt`
  - `ActiveSessionDataSource.kt`
- `core/database/src/commonMain/kotlin/com/yoke/gainful/database/GainfulDatabase.kt`
  - Room schema `core/database/schemas/com.yoke.gainful.database.GainfulDatabase/10.json`
- `core/proto/src/commonMain/proto/com/yoke/gainful/proto/`
  - `gainful_data.proto`, `account_data.proto`, `local_account.proto`,
    `active_session.proto`, `legacy_account_migration.proto`
- `core/common/src/jvmMain/kotlin/com/yoke/gainful/common/DesktopAppData.kt`
  - Desktop data directory resolution and legacy temporary-directory migration
- `desktopApp/src/main/kotlin/com/yoke/gainful/DesktopInstance.kt`
  - Desktop single-instance lock and window activation
