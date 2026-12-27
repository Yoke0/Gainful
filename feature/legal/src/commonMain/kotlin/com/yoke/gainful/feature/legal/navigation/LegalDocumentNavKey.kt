package com.yoke.gainful.feature.legal.navigation

import androidx.navigation3.runtime.NavKey
import com.yoke.gainful.feature.legal.LegalDocument
import kotlinx.serialization.Serializable

@Serializable
data class LegalDocumentNavKey(
    val document: LegalDocument,
) : NavKey
