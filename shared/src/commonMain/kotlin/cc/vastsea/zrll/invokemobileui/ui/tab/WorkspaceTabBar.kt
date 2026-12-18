package cc.vastsea.zrll.invokemobileui.ui.tab

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.ui.navigation.WorkspaceScreen
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.ViewBlurStyle
import io.github.suqi8.coui.kmp.blur.couiViewBlur
import io.github.suqi8.coui.kmp.effect.LocalMaterialBackdrop
import io.github.suqi8.coui.kmp.effect.MaterialBackdropProvider
import io.github.suqi8.coui.kmp.effect.MaterialBackdropSpec
import io.github.suqi8.coui.kmp.shader.isRuntimeShaderSupported

import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Favorites
import io.github.suqi8.coui.kmp.icon.extended.FavoritesFill
import io.github.suqi8.coui.kmp.icon.extended.GridView
import io.github.suqi8.coui.kmp.icon.extended.GridViewFill
import io.github.suqi8.coui.kmp.icon.extended.Notes
import io.github.suqi8.coui.kmp.icon.extended.NotesFill
import io.github.suqi8.coui.kmp.icon.extended.Settings
import io.github.suqi8.coui.kmp.icon.extended.SettingsFill

internal sealed interface WorkspaceTab : WorkspaceScreen

internal val workspaceTabs = listOf(GenerateTab, QueueTab, GalleryTab, SettingsTab)

@Composable
internal fun WorkspaceTabBar(
    selectedTab: WorkspaceTab,
    visible: Boolean,
    backdrop: LayerBackdrop?,
    onSelect: (WorkspaceTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalMaterialBackdrop provides rememberMaterialBackdropProvider(backdrop)) {
        FloatingNavigationBar(modifier = modifier, visible = visible) {
            FloatingNavigationBarItem(
                selected = selectedTab == GenerateTab,
                onClick = { onSelect(GenerateTab) },
                icon = COUIIcons.Favorites,
                selectedIcon = COUIIcons.FavoritesFill,
                label = stringResource(GenerateTab.title),
            )
            FloatingNavigationBarItem(
                selected = selectedTab == QueueTab,
                onClick = { onSelect(QueueTab) },
                icon = COUIIcons.Notes,
                selectedIcon = COUIIcons.NotesFill,
                label = stringResource(QueueTab.title),
            )
            FloatingNavigationBarItem(
                selected = selectedTab == GalleryTab,
                onClick = { onSelect(GalleryTab) },
                icon = COUIIcons.GridView,
                selectedIcon = COUIIcons.GridViewFill,
                label = stringResource(GalleryTab.title),
            )
            FloatingNavigationBarItem(
                selected = selectedTab == SettingsTab,
                onClick = { onSelect(SettingsTab) },
                icon = COUIIcons.Settings,
                selectedIcon = COUIIcons.SettingsFill,
                label = stringResource(SettingsTab.title),
            )
        }
    }
}

@Composable
internal fun WorkspaceTabBarSpace() {
    val bottomInset = FloatingNavigationBarDefaults.bottomInsets()
        .asPaddingValues()
        .calculateBottomPadding()
    Spacer(
        Modifier.height(
            FloatingNavigationBarDefaults.VerticalOutSidePadding +
                FloatingNavigationBarDefaults.Height + bottomInset,
        ),
    )
}

@Composable
private fun rememberMaterialBackdropProvider(backdrop: LayerBackdrop?): MaterialBackdropProvider? =
    remember(backdrop) {
        if (backdrop == null || !isRuntimeShaderSupported()) {
            null
        } else {
            object : MaterialBackdropProvider {
                override fun materialBackdrop(spec: MaterialBackdropSpec, shape: Shape): Modifier =
                    Modifier.couiViewBlur(backdrop, style = spec.toViewBlurStyle(), shape = shape)

                override fun animatedMaterialBackdrop(
                    spec: () -> MaterialBackdropSpec,
                    shape: Shape,
                ): Modifier = Modifier.couiViewBlur(backdrop, style = { spec().toViewBlurStyle() }, shape = shape)
            }
        }
    }

private fun MaterialBackdropSpec.toViewBlurStyle() = ViewBlurStyle(
    blurRadiusPx = blurRadiusPx,
    layer1 = layer1,
    mode1 = mode1,
    layer2 = layer2,
    mode2 = mode2,
)
