package cc.vastsea.zrll.invokemobileui.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.ConnectionState
import cc.vastsea.zrll.invokemobileui.ui.component.AppScaffold
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.LocalPageInsets
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.cancel_connection
import invokemobileui.shared.generated.resources.check_connection
import invokemobileui.shared.generated.resources.connect_to_invokeai
import invokemobileui.shared.generated.resources.connecting_to_invokeai
import invokemobileui.shared.generated.resources.email
import invokemobileui.shared.generated.resources.email_prompt
import invokemobileui.shared.generated.resources.hide_password
import invokemobileui.shared.generated.resources.keep_signed_in
import invokemobileui.shared.generated.resources.password
import invokemobileui.shared.generated.resources.password_prompt
import invokemobileui.shared.generated.resources.server_address
import invokemobileui.shared.generated.resources.server_address_example
import invokemobileui.shared.generated.resources.server_address_prompt
import invokemobileui.shared.generated.resources.server_version_host
import invokemobileui.shared.generated.resources.show_password
import invokemobileui.shared.generated.resources.retry_saved_connection
import invokemobileui.shared.generated.resources.sign_in
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Checkbox
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.InputView
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.basic.TextFieldMode
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Hide
import io.github.suqi8.coui.kmp.icon.extended.Show
import io.github.suqi8.coui.kmp.theme.COUITheme

@Composable
internal fun ConnectionScreen(state: ConnectionState) {
    AppScaffold(if (state.checkedServer == null) stringResource(Res.string.connect_to_invokeai) else stringResource(Res.string.sign_in)) {
        if (state.loading) ConnectionLoading(state) else ConnectionForm(state)
    }
}

@Composable
private fun ConnectionLoading(state: ConnectionState) {
    Column(
        modifier = Modifier.fillMaxSize().padding(LocalPageInsets.current).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(size = 48.dp)
        Text(
            text = stringResource(Res.string.connecting_to_invokeai),
            modifier = Modifier.padding(top = 20.dp),
            color = COUITheme.colorScheme.labelSecondary,
            style = COUITheme.textStyles.bodyL,
        )
        Spacer(Modifier.heightIn(min = 24.dp))
        Button(
            onClick = state::cancelConnection,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.cancel_connection))
        }
    }
}

@Composable
private fun ConnectionForm(state: ConnectionState) {
    val keyboard = LocalSoftwareKeyboardController.current
    val checked = state.checkedServer
    var email by remember(checked) { mutableStateOf("") }
    var password by remember(checked) { mutableStateOf("") }
    var passwordVisible by remember(checked) { mutableStateOf(false) }
    var rememberLogin by remember(checked) { mutableStateOf(false) }
    val submit = {
        keyboard?.hide()
        if (checked == null) {
            state.test()
        } else if (email.isNotBlank() && password.isNotEmpty()) {
            state.login(email, password, rememberLogin)
            password = ""
        }
    }

    Box(
        Modifier.fillMaxSize().padding(LocalPageInsets.current).verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                if (checked == null) stringResource(Res.string.server_address_prompt)
                else stringResource(Res.string.server_version_host, checked.version, checked.address.host),
                color = COUITheme.colorScheme.labelSecondary,
            )
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                TextField(
                    value = state.address,
                    onValueChange = state::edit,
                    label = stringResource(Res.string.server_address),
                    modifier = Modifier.fillMaxWidth(),
                    backgroundMode = TextFieldMode.Rectangle,
                    enabled = !state.loading,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (checked == null) submit() }),
                )
                if (checked == null) {
                    Text(
                        stringResource(Res.string.server_address_example),
                        modifier = Modifier.padding(top = 8.dp),
                        color = COUITheme.colorScheme.labelSecondary,
                    )
                }
            }
            if (checked != null) key(checked.address) {
                InputView(
                    value = email,
                    onValueChange = { email = it },
                    title = stringResource(Res.string.email),
                    label = stringResource(Res.string.email_prompt),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                )
                InputView(
                    value = password,
                    onValueChange = { password = it },
                    title = stringResource(Res.string.password),
                    label = stringResource(Res.string.password_prompt),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }, enabled = !state.loading) {
                            Icon(
                                imageVector = if (passwordVisible) COUIIcons.Hide else COUIIcons.Show,
                                contentDescription = stringResource(if (passwordVisible) Res.string.hide_password else Res.string.show_password),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                if (state.supportsPersistentLogin) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                            value = rememberLogin,
                            enabled = !state.loading,
                            role = Role.Checkbox,
                            onValueChange = { rememberLogin = it },
                        ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            state = if (rememberLogin) ToggleableState.On else ToggleableState.Off,
                            onClick = null,
                            modifier = Modifier.clearAndSetSemantics {},
                            enabled = !state.loading,
                        )
                        Text(stringResource(Res.string.keep_signed_in))
                    }
                }
            }
            state.error?.let { FormMessage(it, error = true) }
            if (state.canRetryRestore) {
                Button(onClick = state::retryRestore, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.retry_saved_connection))
                }
            }
            Button(
                onClick = submit,
                modifier = Modifier.fillMaxWidth(),
                enabled = if (checked == null) state.address.isNotBlank()
                else email.isNotBlank() && password.isNotEmpty(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(if (checked == null) stringResource(Res.string.check_connection) else stringResource(Res.string.sign_in))
            }
        }
    }
}
