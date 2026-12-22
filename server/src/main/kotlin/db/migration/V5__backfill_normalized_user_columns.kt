@file:Suppress("ktlint:standard:class-naming")

package db.migration

import com.yoke.gainful.server.migration.UserNormalizationBackfill
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

class V5__backfill_normalized_user_columns : BaseJavaMigration() {
    override fun migrate(context: Context) {
        UserNormalizationBackfill.migrate(context.connection)
    }
}
