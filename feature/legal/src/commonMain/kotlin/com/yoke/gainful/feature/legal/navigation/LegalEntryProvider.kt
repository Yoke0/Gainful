package com.yoke.gainful.feature.legal.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.yoke.gainful.feature.legal.LegalDocumentScreen
import com.yoke.gainful.navigation.Navigator

fun EntryProviderScope<NavKey>.legalEntry(navigator: Navigator) {
    entry<LegalDocumentNavKey> { key ->
        LegalDocumentScreen(
            document = key.document,
            onBack = { navigator.goBack() },
        )
    }
}
