package cc.vastsea.zrll.invokemobileui.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.invoke.ConnectionState
import cc.vastsea.zrll.invokemobileui.ui.component.AppScaffold
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.LocalPageInsets
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Checkbox
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.InputView
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.basic.TextFieldMode
import io.github.suqi8.coui.kmp.theme.COUITheme

@Composable
internal fun ConnectionScreen(state: ConnectionState) {
    AppScaffold(if (state.checkedServer == null) "Connect to InvokeAI" else "Sign in") {
        ConnectionForm(state)
    }
}

@Composable
private fun ConnectionForm(state: ConnectionState) {
    val keyboard = LocalSoftwareKeyboardController.current
    val checked = state.checkedServer
    var email by remember(checked) { mutableStateOf("") }
    var password by remember(checked) { mutableStateOf("") }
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
                if (checked == null) "Enter the address of your InvokeAI server."
                else "InvokeAI ${checked.version} at ${checked.address.host}",
                color = COUITheme.colorScheme.labelSecondary,
            )
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                TextField(
                    value = state.address,
                    onValueChange = state::edit,
                    label = "Server address",
                    modifier = Modifier.fillMaxWidth(),
                    backgroundMode = TextFieldMode.Rectangle,
                    enabled = !state.loading,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (checked == null) submit() }),
                )
                if (checked == null) {
                    Text(
                        "For example, http://192.168.1.10:9090",
                        modifier = Modifier.padding(top = 8.dp),
                        color = COUITheme.colorScheme.labelSecondary,
                    )
                }
            }
            if (checked != null) key(checked.address) {
                InputView(
                    value = email,
                    onValueChange = { email = it },
                    title = "Email",
                    label = "Enter your email",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                )
                InputView(
                    value = password,
                    onValueChange = { password = it },
                    title = "Password",
                    label = "Enter your password",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                    showPasswordToggle = true,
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
                        Text("Keep me signed in")
                    }
                }
            }
            state.error?.let { FormMessage(it, error = true) }
            Button(
                onClick = submit,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.loading && if (checked == null) state.address.isNotBlank()
                else email.isNotBlank() && password.isNotEmpty(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                if (state.loading) CircularProgressIndicator(size = 20.dp)
                else Text(if (checked == null) "Check connection" else "Sign in")
            }
        }
    }
}
