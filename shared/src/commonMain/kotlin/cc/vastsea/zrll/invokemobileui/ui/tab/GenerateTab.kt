package cc.vastsea.zrll.invokemobileui.ui.tab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.invoke.connectionError
import cc.vastsea.zrll.invokemobileui.invoke.generation.ComponentQuery
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationComponent
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationModels
import cc.vastsea.zrll.invokemobileui.invoke.generation.OfficialGenerationCompiler
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationForm
import cc.vastsea.zrll.invokemobileui.invoke.generation.MaxPromptLength
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.ImageSizeList
import cc.vastsea.zrll.invokemobileui.ui.component.ModelList
import cc.vastsea.zrll.invokemobileui.ui.component.pageContentPadding
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGallery
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGeneration
import invokemobileui.shared.generated.resources.*
import io.github.hristogochev.vortex.navigator.LocalNavigator
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.InputView
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data object GenerateTab : WorkspaceTab {
    override val title get() = Res.string.generate_tab

    @Composable
    override fun Content() {
        val (project, form, queue, catalog) = LocalGeneration.current
        val gallery = LocalGallery.current
        val board = gallery.board
        val models = catalog.models
        val navigator = checkNotNull(LocalNavigator.current)
        val scope = rememberCoroutineScope()
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val modelProblem = form.modelProblem(models)
        val policy = models?.policy(models.mainModel(form.modelKey))
        val query = form.componentQuery(models)
        val loaded by produceState<ComponentLoad?>(null, models, query) {
            if (models == null || query == null) {
                value = null
            } else {
                value = try {
                    ComponentLoad(models, query, OfficialGenerationCompiler.components(models, query))
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    ComponentLoad(models, query, error = connectionError(failure))
                }
            }
        }
        val components = loaded?.takeIf { it.models === models && it.query == query }
        val slots = components?.slots
        // Keep the previous layout until the compiler returns the next set of component rows.
        val visibleComponents = components ?: loaded?.takeIf { query != null && it.models === models }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InputView(
                    value = form.prompt,
                    onValueChange = { form.prompt = it },
                    modifier = Modifier.fillMaxWidth(),
                    title = stringResource(Res.string.generation_prompt),
                    label = stringResource(Res.string.generation_prompt_placeholder),
                    singleLine = false,
                    maxLines = 8,
                    showCount = true,
                    maxCount = MaxPromptLength,
                )
            }
            item {
                ModelList(
                    form = form,
                    models = models,
                    loading = catalog.loading,
                    displayedModelKey = visibleComponents?.query?.modelKey ?: form.modelKey,
                    slots = visibleComponents?.slots.orEmpty(),
                    onSelectComponent = { key, value ->
                        if (slots != null && form.componentQuery(models) == query) {
                            form.selectComponent(key, value, slots)
                        }
                    },
                    refresh = { scope.launch { catalog.refresh() } },
                )
            }
            item {
                ImageSizeList(form, policy)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = stringResource(if (form.advanced) Res.string.generation_hide_advanced else Res.string.generation_advanced),
                        onClick = { form.advanced = !form.advanced },
                    )
                    if (form.advanced) AdvancedSettings(form, policy?.defaultSteps ?: 8, onDone = { focus.clearFocus() })
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (board != null) Text(stringResource(Res.string.generation_destination, board.name))
                    else if (!gallery.loading) FormMessage(UiMessage(Res.string.no_boards), error = true)

                    (catalog.error ?: modelProblem)?.let {
                        FormMessage(it, error = true)
                        Button(onClick = { scope.launch { catalog.refresh() } }) {
                            Text(stringResource(Res.string.generation_reload_models))
                        }
                    }
                    components?.error?.let { FormMessage(it, error = true) }
                    if (queue.pending == null) {
                        queue.submitError?.let { FormMessage(it, error = true) }
                    }
                    if (!queue.loaded) queue.syncError?.let { FormMessage(it, error = true) }
                    if (queue.pending != null && !queue.busy) {
                        FormMessage(UiMessage(Res.string.queue_waiting_receipt), error = false)
                        Button(onClick = { navigator.current = QueueTab }) { Text(stringResource(Res.string.queue_tab)) }
                    }
                    Button(
                        onClick = {
                            val target = gallery.board ?: return@Button
                            if (form.componentQuery(models) != query) return@Button
                            val parameters = form.parameters(models ?: return@Button, slots ?: return@Button) ?: return@Button
                            focus.clearFocus()
                            keyboard?.hide()
                            queue.submit(target, parameters, models) {
                                if (gallery.project?.id == project.id && navigator.current == GenerateTab) {
                                    navigator.current = QueueTab
                                }
                            }
                        },
                        enabled = board != null && !gallery.loading && queue.canSubmit && !catalog.loading &&
                            models != null && modelProblem == null && form.prompt.isNotBlank() &&
                            slots != null && slots.all { it.selectionValid } &&
                            policy != null && form.effectiveResolution(policy) != null &&
                            form.validSteps && form.validSeed,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(stringResource(if (queue.busy) Res.string.generation_submitting else Res.string.generation_submit))
                    }
                }
            }
        }
    }
}

private data class ComponentLoad(
    val models: GenerationModels,
    val query: ComponentQuery,
    val slots: List<GenerationComponent>? = null,
    val error: UiMessage? = null,
)

@Composable
private fun AdvancedSettings(form: GenerationForm, defaultSteps: Int, onDone: () -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextField(
            state = form.steps,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(Res.string.generation_steps, defaultSteps),
            isError = !form.validSteps,
            lineLimits = TextFieldLineLimits.SingleLine,
            maxCount = 3,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            onKeyboardAction = { onDone() },
        )
        TextField(
            state = form.seed,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(Res.string.generation_seed),
            isError = !form.validSeed,
            lineLimits = TextFieldLineLimits.SingleLine,
            maxCount = 10,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            onKeyboardAction = { onDone() },
        )
        if (!form.validSteps || !form.validSeed) {
            FormMessage(UiMessage(if (!form.validSteps) Res.string.generation_steps_range else Res.string.generation_seed_range), error = true)
        }
    }
}
