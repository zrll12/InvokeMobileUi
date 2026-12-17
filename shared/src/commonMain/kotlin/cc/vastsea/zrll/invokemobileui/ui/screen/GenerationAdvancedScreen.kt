package cc.vastsea.zrll.invokemobileui.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationForm
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.pageContentPadding
import cc.vastsea.zrll.invokemobileui.ui.navigation.WorkspaceScreen
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.generation_advanced
import invokemobileui.shared.generated.resources.generation_seed
import invokemobileui.shared.generated.resources.generation_seed_range
import invokemobileui.shared.generated.resources.generation_steps
import invokemobileui.shared.generated.resources.generation_steps_range
import io.github.hristogochev.vortex.transitions.SlideTransition
import io.github.suqi8.coui.kmp.basic.TextField

internal data class GenerationAdvancedScreen(
    val form: GenerationForm,
    val defaultSteps: Int,
) : WorkspaceScreen {
    override val key: String get() = "generation-advanced"
    override val title get() = Res.string.generation_advanced
    override val onAppearTransition get() = SlideTransition.Horizontal.Appear
    override val onDisappearTransition get() = SlideTransition.Horizontal.Disappear

    @Composable
    override fun Content() {
        val focus = LocalFocusManager.current
        Column(
            Modifier.fillMaxSize().padding(pageContentPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
                TextField(
                    state = form.steps,
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.generation_steps, defaultSteps),
                    isError = !form.validSteps,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    maxCount = 3,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    onKeyboardAction = { focus.clearFocus() },
                )
                TextField(
                    state = form.seed,
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.generation_seed),
                    isError = !form.validSeed,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    maxCount = 10,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    onKeyboardAction = { focus.clearFocus() },
                )
                if (!form.validSteps || !form.validSeed) {
                    FormMessage(
                        UiMessage(if (!form.validSteps) Res.string.generation_steps_range else Res.string.generation_seed_range),
                        error = true,
                    )
                }
        }
    }
}
