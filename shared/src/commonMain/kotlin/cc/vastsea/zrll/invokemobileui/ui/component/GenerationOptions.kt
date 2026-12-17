package cc.vastsea.zrll.invokemobileui.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationForm
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationComponent
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationModel
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationModels
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationModelPolicy
import cc.vastsea.zrll.invokemobileui.invoke.generation.ImageRatio
import cc.vastsea.zrll.invokemobileui.invoke.generation.ImageResolution
import invokemobileui.shared.generated.resources.*
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference

@Composable
internal fun ModelList(
    form: GenerationForm,
    models: GenerationModels?,
    loading: Boolean,
    displayedModelKey: String?,
    slots: List<GenerationComponent>,
    onSelectComponent: (String, String?) -> Unit,
    refresh: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        CardListGroup {
            item {
                ModelSelect(
                    title = stringResource(Res.string.generation_model),
                    selected = models?.mainModel(displayedModelKey),
                    items = models?.main.orEmpty(),
                    isSupported = { models?.supportsGeneration(it) == true },
                    onSelect = { key -> models?.let { form.selectMainModel(key, it) } },
                    emptyLabel = stringResource(
                        if (loading) Res.string.generation_loading_models else Res.string.generation_choose_model,
                    ),
                    refresh = refresh,
                )
            }
            slots.filter(GenerationComponent::showInForm).forEach { slot ->
                item {
                    var options = slot.candidateKeys.mapNotNull { models?.model(it) }.map { candidate ->
                        DropdownItem(
                            text = candidate.name,
                            selected = candidate.key == slot.selectedKey,
                            onClick = { onSelectComponent(slot.key, candidate.key) },
                        )
                    }
                    if (!slot.required && slot.selectedKey != null) {
                        options = options + DropdownItem(
                            text = stringResource(Res.string.generation_clear_component),
                            onClick = { onSelectComponent(slot.key, null) },
                        )
                    }
                    val selected = slot.selectedKey in slot.candidateKeys
                    OverlayDropdownPreference(
                        title = when (slot.key) {
                            "vae" -> stringResource(Res.string.generation_vae)
                            else -> slot.label
                        },
                        summary = when {
                            options.isEmpty() && slot.required -> stringResource(Res.string.generation_component_missing)
                            selected -> null
                            else -> stringResource(Res.string.generation_choose_model)
                        },
                        enabled = options.isNotEmpty(),
                        entry = DropdownEntry(items = options),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ImageSizeList(form: GenerationForm, policy: GenerationModelPolicy?) {
    val grid = policy?.dimensions?.grid ?: 1
    val resolutions = policy?.dimensions?.choices(form.ratio) ?: ImageResolution.entries
    val selectedResolution = policy?.let(form::effectiveResolution) ?: form.resolution
    Card(Modifier.fillMaxWidth()) {
        CardListGroup {
            item {
                OverlayDropdownPreference(
                    title = stringResource(Res.string.generation_ratio),
                    entry = DropdownEntry(items = ImageRatio.entries.map { ratio ->
                        DropdownItem(ratio.label, selected = form.ratio == ratio, onClick = { form.ratio = ratio })
                    }),
                )
            }
            item {
                OverlayDropdownPreference(
                    title = stringResource(Res.string.generation_resolution),
                    enabled = resolutions.isNotEmpty(),
                    entry = DropdownEntry(items = resolutions.map { resolution ->
                        DropdownItem(
                            text = resolution.dimensions(form.ratio, grid).label,
                            selected = selectedResolution == resolution,
                            onClick = { form.resolution = resolution },
                        )
                    }),
                )
            }
        }
    }
}

@Composable
private fun ModelSelect(
    title: String,
    selected: GenerationModel?,
    items: List<GenerationModel>,
    isSupported: (GenerationModel) -> Boolean,
    onSelect: (String) -> Unit,
    emptyLabel: String,
    refresh: (() -> Unit)? = null,
) {
    val unsupported = stringResource(Res.string.generation_model_unsupported)
    val options = items.map { model ->
        val supported = isSupported(model)
        DropdownItem(
            text = model.name,
            enabled = supported,
            selected = selected == model,
            summary = if (supported) null else unsupported,
            onClick = { onSelect(model.key) }.takeIf { supported },
        )
    }
    val refreshOption = refresh?.let { DropdownItem(stringResource(Res.string.generation_reload_models), onClick = it) }
    OverlayDropdownPreference(
        title = title,
        summary = emptyLabel.takeIf { selected == null },
        enabled = options.isNotEmpty() || refreshOption != null,
        entry = DropdownEntry(items = options + listOfNotNull(refreshOption)),
    )
}
