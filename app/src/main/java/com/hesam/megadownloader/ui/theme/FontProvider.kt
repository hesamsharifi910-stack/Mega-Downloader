package com.hesam.megadownloader.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.hesam.megadownloader.R

/**
 * Native Android FontProvider abstraction (v2 Specification Section 4).
 *
 * NOTE — BLOCKED EXTERNAL TOOL:
 * FontWizard (https://github.com/karnyadavdev/FontWizard) is a Windows desktop utility
 * and is NOT an Android library; it is intentionally excluded and marked BLOCKED.
 *
 * This abstraction provides licensed, locally bundled Vazirmatn with full Persian/Arabic
 * script coverage and safe fallback to the system sans-serif family.
 */
interface FontProvider {
    val displayName: String
    val supportsPersianScript: Boolean
    val licenseNote: String
    fun primaryFamily(): FontFamily
    fun displayFamily(): FontFamily = primaryFamily()
    fun fallbackFamily(): FontFamily = FontFamily.SansSerif
}

object VazirmatnFontProvider : FontProvider {
    override val displayName: String = "Vazirmatn"
    override val supportsPersianScript: Boolean = true
    override val licenseNote: String = "SIL Open Font License 1.1 (bundled local TTF)"

    private val family: FontFamily by lazy {
        runCatching {
            FontFamily(
                Font(R.font.vazirmatn, FontWeight.Normal),
                Font(R.font.vazirmatn, FontWeight.Medium),
                Font(R.font.vazirmatn, FontWeight.SemiBold),
                Font(R.font.vazirmatn, FontWeight.Bold)
            )
        }.getOrDefault(FontFamily.SansSerif)
    }

    override fun primaryFamily(): FontFamily = family
}
