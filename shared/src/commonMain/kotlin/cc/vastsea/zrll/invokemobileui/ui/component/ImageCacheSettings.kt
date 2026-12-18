package cc.vastsea.zrll.invokemobileui.ui.component

import androidx.compose.runtime.Composable
import cc.vastsea.zrll.invokemobileui.invoke.GalleryState
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.clear_image_cache
import invokemobileui.shared.generated.resources.clearing_image_cache
import invokemobileui.shared.generated.resources.image_cache_age
import invokemobileui.shared.generated.resources.image_cache_limit
import invokemobileui.shared.generated.resources.image_cache_retention
import invokemobileui.shared.generated.resources.image_cache_usage
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference

@Composable
internal fun ImageCacheSettingsPanel(gallery: GalleryState) {
    val sizes = listOf(128L, 256L, 512L, 1024L, 2048L)
    val ages = listOf(1, 7, 30, 90, 180)
    val settings = gallery.cacheSettings
    CardListGroup {
        item {
            OverlayDropdownPreference(
                title = stringResource(Res.string.image_cache_limit),
                items = sizes.map { "$it MB" },
                selectedIndex = sizes.indexOf(settings.maxBytes / (1024 * 1024)).coerceAtLeast(0),
                onSelectedIndexChange = { index ->
                    gallery.updateImageCacheSettings(settings.copy(maxBytes = sizes[index] * 1024 * 1024))
                },
            )
        }
        item {
            OverlayDropdownPreference(
                title = stringResource(Res.string.image_cache_retention),
                items = ages.map { stringResource(Res.string.image_cache_age, it) },
                selectedIndex = ages.indexOf(settings.maxAgeDays).coerceAtLeast(0),
                onSelectedIndexChange = { index ->
                    gallery.updateImageCacheSettings(settings.copy(maxAgeDays = ages[index]))
                },
            )
        }
        item {
            BasicComponent(
                title = stringResource(Res.string.clear_image_cache),
                summary = if (gallery.cacheClearing) stringResource(Res.string.clearing_image_cache)
                else stringResource(Res.string.image_cache_usage, formatCacheSize(gallery.cacheUsage)),
                enabled = !gallery.cacheClearing,
                onClick = gallery::clearImageCache,
            )
        }
    }
}

private fun formatCacheSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "${bytes / (1024L * 1024 * 1024)} GB"
    bytes >= 1024L * 1024 -> "${bytes / (1024L * 1024)} MB"
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
