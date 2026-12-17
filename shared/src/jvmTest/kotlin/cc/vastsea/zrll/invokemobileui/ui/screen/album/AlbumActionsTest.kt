package cc.vastsea.zrll.invokemobileui.ui.screen.album

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.rememberPlatformServices
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGalleryPlatform
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.album_info
import invokemobileui.shared.generated.resources.save_image
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlbumActionsTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun exportButtonsStayCenteredWhenInfoAppears() {
        for (width in listOf(320, 803, 1200)) {
            val hasInfo = mutableStateOf(false)
            lateinit var labels: List<String>
            val scene = ImageComposeScene(width = width, height = 100, content = {
                val platform = rememberPlatformServices()
                labels = listOf(
                    stringResource(platform.shareLabel),
                    stringResource(Res.string.save_image),
                    stringResource(Res.string.album_info),
                )
                COUITheme {
                    CompositionLocalProvider(LocalGalleryPlatform provides platform) {
                        AlbumActions(enabled = true, hasInfo = hasInfo.value, onInfo = {}, export = {})
                    }
                }
            })
            try {
                fun buttonBounds() = scene.semanticsOwners.flatMap { it.getAllSemanticsNodes(mergingEnabled = true) }
                    .mapNotNull { node ->
                        node.config.getOrNull(SemanticsProperties.ContentDescription)?.singleOrNull()
                            ?.let { it to node.boundsInRoot }
                    }.toMap()
                var frame = 0L
                fun advance(frames: Int = 1) {
                    repeat(frames) { scene.render(frame++ * 16_666_667).close() }
                }
                advance()
                val before = buttonBounds()
                val (share, save, info) = labels
                val shareBounds = before.getValue(share)
                val saveBounds = before.getValue(save)
                assertEquals(width / 2f, (shareBounds.center.x + saveBounds.center.x) / 2f, 1f)
                assertFalse(info in before)

                hasInfo.value = true
                val entering = buildList<Rect> {
                    repeat(60) {
                        advance()
                        val current = buttonBounds()
                        assertEquals(shareBounds, current.getValue(share))
                        assertEquals(saveBounds, current.getValue(save))
                        current[info]?.let(::add)
                    }
                }
                val visible = buttonBounds().getValue(info)
                assertTrue(visible.center.x > saveBounds.right)
                assertTrue(entering.any { it.width > 0f && it.width < visible.width - 1f })

                hasInfo.value = false
                repeat(60) {
                    advance()
                    val current = buttonBounds()
                    assertEquals(shareBounds, current.getValue(share))
                    assertEquals(saveBounds, current.getValue(save))
                }
                assertFalse(info in buttonBounds())
            } finally {
                scene.close()
            }
        }
    }
}
