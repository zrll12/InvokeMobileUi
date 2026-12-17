package cc.vastsea.zrll.invokemobileui.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.i18n.localized
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.cancel
import invokemobileui.shared.generated.resources.choose_or_create
import invokemobileui.shared.generated.resources.create
import invokemobileui.shared.generated.resources.creating
import invokemobileui.shared.generated.resources.name
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference

@Composable
internal fun <T> WorkspaceSelect(
    title: String,
    createTitle: String,
    items: List<T>,
    current: T?,
    nameOf: (T) -> String,
    enabled: Boolean,
    onSelect: (T) -> Unit,
    onCreate: (String, (UiMessage?) -> Unit) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    val name = rememberTextFieldState()
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiMessage?>(null) }

    OverlayDropdownPreference(
        title = title,
        summary = if (current == null) stringResource(Res.string.choose_or_create) else null,
        enabled = enabled,
        entry = DropdownEntry(
            items = items.map { item ->
                DropdownItem(text = nameOf(item), selected = item == current, onClick = { onSelect(item) })
            } + DropdownItem(
                text = createTitle,
                onClick = {
                    name.clearText()
                    error = null
                    showDialog = true
                },
            ),
        ),
    )

    val canSubmit = enabled && !submitting && name.text.isNotBlank()
    fun submit() {
        val enteredName = name.text.toString().trim()
        if (!enabled || submitting || enteredName.isEmpty()) return
        submitting = true
        error = null
        onCreate(enteredName) { message ->
            submitting = false
            if (message == null) showDialog = false else error = message
        }
    }

    OverlayDialog(
        show = showDialog,
        title = createTitle,
        summary = if (submitting) stringResource(Res.string.creating) else error?.localized(),
        onDismissRequest = { if (!submitting) showDialog = false },
        customContent = {
            val focus = remember { FocusRequester() }
            LaunchedEffect(focus) { focus.requestFocus() }
            TextField(
                state = name,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
                label = stringResource(Res.string.name),
                readOnly = submitting,
                maxCount = 300,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                onKeyboardAction = { submit() },
            )
        },
    ) {
        DialogButtonBar(
            negative = DialogButtonBarAction(
                text = stringResource(Res.string.cancel),
                enabled = !submitting,
                onClick = { showDialog = false },
            ),
            positive = DialogButtonBarAction(
                text = stringResource(Res.string.create),
                enabled = canSubmit,
                recommended = true,
                onClick = ::submit,
            ),
        )
    }
}
