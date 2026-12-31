package com.yoke.gainful.datastore

import com.yoke.gainful.model.AccountSettings
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountSettingsDataSourceTest {
    @Test
    fun missingSettings_returnsDefaults() =
        runTest {
            val source = AccountSettingsDataSource(account("a"))

            assertEquals(AccountSettings(), source.settings.first())
        }

    @Test
    fun settersUpdateOnlyTheCurrentAccount() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to AccountDataProto(),
                                "b" to AccountDataProto(),
                            ),
                    ),
                )
            val factory = AccountDataStoreFactory(store)
            val a = AccountSettingsDataSource(factory.forAccount("a"))
            val b = AccountSettingsDataSource(factory.forAccount("b"))

            a.setRefreshMinutes(7)
            a.setOpenTime(8, 15)
            a.setCloseTime(14, 45)
            a.setGainLossColorScheme(GainLossColorScheme.GREEN_UP)
            a.setLastExportAt(1234L)
            a.setLastQuoteRefreshAt(5678L)

            assertEquals(
                AccountSettings(
                    refreshMinutes = 7,
                    openHour = 8,
                    openMinute = 15,
                    closeHour = 14,
                    closeMinute = 45,
                    gainLossColorScheme = GainLossColorScheme.GREEN_UP,
                    lastExportAt = 1234L,
                    lastQuoteRefreshAt = 5678L,
                ),
                a.settings.first(),
            )
            assertEquals(AccountSettings(), b.settings.first())
        }

    private fun account(id: String): AccountDataStore =
        AccountDataStoreFactory(TestDataStore(GainfulDataProto())).forAccount(id)
}
