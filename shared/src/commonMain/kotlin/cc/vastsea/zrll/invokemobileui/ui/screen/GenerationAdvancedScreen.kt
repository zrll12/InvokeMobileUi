package cc.vastsea.zrll.invokemobileui.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationForm
import cc.vastsea.zrll.invokemobileui.ui.component.pageContentPadding
import cc.vastsea.zrll.invokemobileui.ui.navigation.WorkspaceScreen
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.generation_advanced
import invokemobileui.shared.generated.resources.generation_seed
import invokemobileui.shared.generated.resources.generation_seed_input
import invokemobileui.shared.generated.resources.generation_seed_range
import invokemobileui.shared.generated.resources.generation_steps
import io.github.hristogochev.vortex.transitions.SlideTransition
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.preference.InputPreference
import io.github.suqi8.coui.kmp.preference.SliderPreference
import kotlin.math.roundToInt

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
        val stepsValue = form.steps.text.toString().toIntOrNull()
        val sliderValue = (stepsValue ?: defaultSteps).coerceIn(1, 200)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    CardListGroup {
                        item {
                            SliderPreference(
                                value = sliderValue.toFloat(),
                                onValueChange = { value ->
                                    form.steps.setTextAndPlaceCursorAtEnd(value.roundToInt().toString())
                                },
                                title = stringResource(Res.string.generation_steps, defaultSteps),
                                valueText = sliderValue.toString(),
                                valueRange = 1f..200f,
                                showKeyPoints = false,
                            )
                        }
                        item {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            InputPreference(
                                value = form.seed.text.toString(),
                                onValueChange = form.seed::setTextAndPlaceCursorAtEnd,
                                title = stringResource(Res.string.generation_seed),
                                hint = stringResource(Res.string.generation_seed_input),
                                maxCount = 10,
                                errorMessage = if (form.validSeed) "" else stringResource(Res.string.generation_seed_range),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                            )
                        }
                    }
                }
            }
        }
    }
}
