package com.yoke.gainful.server.migration

import com.yoke.gainful.api.rest.AccountRules
import java.sql.Connection
import java.util.UUID

object UserNormalizationBackfill {
    private const val USERNAME_NORMALIZED_MAX_LENGTH = 200
    private const val EMAIL_NORMALIZED_MAX_LENGTH = 400

    fun migrate(connection: Connection) {
        val users = readUsers(connection)
        val usernameConflicts = users.groupBy { it.normalizedUsername }.filterValues { it.size > 1 }
        val emailConflicts = users.groupBy { it.normalizedEmail }.filterValues { it.size > 1 }
        if (usernameConflicts.isNotEmpty() || emailConflicts.isNotEmpty()) {
            throw IllegalStateException(conflictMessage(usernameConflicts, emailConflicts))
        }
        users.forEach { user ->
            check(user.normalizedUsername.length <= USERNAME_NORMALIZED_MAX_LENGTH) {
                "Normalized username for user ${user.idString} exceeds $USERNAME_NORMALIZED_MAX_LENGTH characters."
            }
            check(user.normalizedEmail.length <= EMAIL_NORMALIZED_MAX_LENGTH) {
                "Normalized email for user ${user.idString} exceeds $EMAIL_NORMALIZED_MAX_LENGTH characters."
            }
        }
        if (users.isEmpty()) return

        val runId = UUID.randomUUID().toString()
        updateTemporaryValues(connection, users, runId)
        updateNormalizedValues(connection, users)
        normalizeEmails(connection, users)
    }

    private fun readUsers(connection: Connection): List<UserRow> =
        connection.prepareStatement("SELECT id, username, email FROM users ORDER BY id").use { statement ->
            statement.executeQuery().use { resultSet ->
                buildList {
                    while (resultSet.next()) {
                        val id = resultSet.getObject("id")
                        val username = resultSet.getString("username")
                        val email = resultSet.getString("email")
                        add(
                            UserRow(
                                id = id,
                                idString = id.toString(),
                                email = email,
                                normalizedUsername = AccountRules.normalizeUsername(username),
                                normalizedEmail = AccountRules.normalizeEmail(email),
                            ),
                        )
                    }
                }
            }
        }

    private fun updateTemporaryValues(
        connection: Connection,
        users: List<UserRow>,
        runId: String,
    ) {
        connection
            .prepareStatement("UPDATE users SET username_normalized = ?, email_normalized = ? WHERE id = ?")
            .use { statement ->
                users.forEach { user ->
                    val temporaryValue = "mig_${runId}_${user.idString}"
                    statement.setString(1, temporaryValue)
                    statement.setString(2, temporaryValue)
                    statement.setObject(3, user.id)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
    }

    private fun updateNormalizedValues(
        connection: Connection,
        users: List<UserRow>,
    ) {
        connection
            .prepareStatement("UPDATE users SET username_normalized = ?, email_normalized = ? WHERE id = ?")
            .use { statement ->
                users.forEach { user ->
                    statement.setString(1, user.normalizedUsername)
                    statement.setString(2, user.normalizedEmail)
                    statement.setObject(3, user.id)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
    }

    private fun normalizeEmails(
        connection: Connection,
        users: List<UserRow>,
    ) {
        val updates = users.filter { it.email != it.normalizedEmail }
        if (updates.isEmpty()) return

        connection.prepareStatement("UPDATE users SET email = ? WHERE id = ?").use { statement ->
            updates.forEach { user ->
                statement.setString(1, user.normalizedEmail)
                statement.setObject(2, user.id)
                statement.addBatch()
            }
            statement.executeBatch()
        }
    }

    private fun conflictMessage(
        usernameConflicts: Map<String, List<UserRow>>,
        emailConflicts: Map<String, List<UserRow>>,
    ): String =
        buildString {
            append("Cannot normalize users: ")
            val conflicts = mutableListOf<String>()
            if (usernameConflicts.isNotEmpty()) {
                conflicts += "duplicate normalized usernames ${formatConflicts(usernameConflicts)}"
            }
            if (emailConflicts.isNotEmpty()) {
                conflicts += "duplicate normalized emails ${formatConflicts(emailConflicts)}"
            }
            append(conflicts.joinToString("; "))
            append(". Resolve the conflicting accounts manually and rerun the migration.")
        }

    private fun formatConflicts(conflicts: Map<String, List<UserRow>>): String =
        conflicts.entries.joinToString(prefix = "[", postfix = "]") { (value, users) ->
            "'$value' (user ids: ${users.joinToString { it.idString }})"
        }

    private data class UserRow(
        val id: Any,
        val idString: String,
        val email: String,
        val normalizedUsername: String,
        val normalizedEmail: String,
    )
}
