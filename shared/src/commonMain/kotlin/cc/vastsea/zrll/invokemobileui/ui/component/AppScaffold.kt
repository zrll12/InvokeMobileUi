package cc.vastsea.zrll.invokemobileui.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.TopAppBar
import io.github.suqi8.coui.kmp.basic.TopAppBarState
import io.github.suqi8.coui.kmp.basic.rememberTopAppBarState
import io.github.suqi8.coui.kmp.basic.glowScrollOffsetPx
import io.github.suqi8.coui.kmp.blur.TopAppBarGlow
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.shader.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.theme.COUITheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppScaffold(
    title: String,
    pageKey: String = title,
    blurTopBar: Boolean = false,
    topBarState: TopAppBarState? = null,
    navigationIcon: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val compact = LocalWindowInfo.current.containerSize.height in 1 until with(density) { 480.dp.roundToPx() }
    val keyboardVisible = WindowInsets.ime.getBottom(density) > 0
    val scrollBehavior = key(pageKey, compact) {
        COUIScrollBehavior(state = topBarState ?: rememberTopAppBarState())
    }
    val colors = COUITheme.colorScheme
    val backdrop = if (blurTopBar && isRuntimeShaderSupported()) {
        rememberLayerBackdrop {
            // The Scaffold background is outside this recording. Include it in the blur samples.
            drawRect(colors.backgroundWithCard)
            drawContent()
        }
    } else null
    val glow: (@Composable BoxScope.() -> Unit)? = backdrop?.let {
        {
            TopAppBarGlow(
                backdrop = it,
                scrollOffsetPx = scrollBehavior.glowScrollOffsetPx(),
                isDark = colors.isDark,
                baseColor = colors.backgroundWithCard,
                enabled = true,
            )
        }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .imePadding(),
        topBar = {
            val color = if (backdrop != null) Color.Transparent else colors.backgroundWithCard
            if (compact) {
                SmallTopAppBar(
                    title = title,
                    navigationIcon = navigationIcon,
                    color = color,
                    glow = glow,
                )
            } else {
                TopAppBar(
                    title = title,
                    navigationIcon = navigationIcon,
                    scrollBehavior = scrollBehavior,
                    color = color,
                    glow = glow,
                )
            }
        },
        bottomBar = { if (!keyboardVisible) bottomBar() },
        floatingActionButton = floatingActionButton,
    ) { padding ->
        Box(
            Modifier.fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .consumeWindowInsets(padding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        ) {
            CompositionLocalProvider(LocalPageInsets provides padding) { content() }
        }
    }
}

internal val LocalPageInsets = staticCompositionLocalOf { PaddingValues(0.dp) }

@Composable
internal fun pageContentPadding(horizontal: Dp = 16.dp, bottom: Dp = 16.dp): PaddingValues {
    val insets = LocalPageInsets.current
    return remember(insets, horizontal, bottom) {
        object : PaddingValues {
            override fun calculateLeftPadding(layoutDirection: LayoutDirection) =
                insets.calculateLeftPadding(layoutDirection) + horizontal
            override fun calculateTopPadding() = insets.calculateTopPadding() + 12.dp
            override fun calculateRightPadding(layoutDirection: LayoutDirection) =
                insets.calculateRightPadding(layoutDirection) + horizontal
            override fun calculateBottomPadding() = insets.calculateBottomPadding() + bottom
        }
    }
}
