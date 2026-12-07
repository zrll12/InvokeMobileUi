package cc.vastsea.zrll.invokemobileui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.compose_multiplatform
import io.github.hristogochev.vortex.tab.Tab
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Home
import io.github.suqi8.coui.kmp.icon.extended.Info
import io.github.suqi8.coui.kmp.theme.COUITheme
import org.jetbrains.compose.resources.painterResource

internal interface AppTab : Tab {
    val label: String
    val title: String
        get() = label
    val icon: ImageVector
}

internal data object HomeTab : AppTab {
    override val index: UInt = 0u
    override val label: String = "Home"
    override val title: String = "InvokeMobileUi"
    override val icon: ImageVector
        get() = COUIIcons.Home

    @Composable
    override fun Content() {
        var showContent by rememberSaveable { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(
                onClick = { showContent = !showContent },
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text("Click me!")
            }
            AnimatedVisibility(showContent) {
                val greeting = remember { Greeting().greet() }
                Card(
                    modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            painter = painterResource(Res.drawable.compose_multiplatform),
                            contentDescription = null,
                            modifier = Modifier.size(160.dp),
                        )
                        Text("Compose: $greeting", textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

internal data object AboutTab : AppTab {
    override val index: UInt = 1u
    override val label: String = "About"
    override val icon: ImageVector
        get() = COUIIcons.Info

    @Composable
    override fun Content() {
        val platformName = remember { getPlatform().name }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(
                modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text("InvokeMobileUi", style = COUITheme.textStyles.headlineS)
                Text(platformName, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
