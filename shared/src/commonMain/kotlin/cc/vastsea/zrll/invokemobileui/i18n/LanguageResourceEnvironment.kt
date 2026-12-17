@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
@file:OptIn(org.jetbrains.compose.resources.InternalResourceApi::class)

package cc.vastsea.zrll.invokemobileui.i18n

import org.jetbrains.compose.resources.DensityQualifier
import org.jetbrains.compose.resources.LanguageQualifier
import org.jetbrains.compose.resources.RegionQualifier
import org.jetbrains.compose.resources.ResourceEnvironment
import org.jetbrains.compose.resources.ThemeQualifier

// Compose 1.11 can read strings from an explicit environment, but does not expose its constructor.
internal fun AppLanguage.resourceEnvironment() = ResourceEnvironment(
    LanguageQualifier(tag.substringBefore('-')),
    RegionQualifier(""),
    ThemeQualifier.LIGHT,
    DensityQualifier.MDPI,
)
