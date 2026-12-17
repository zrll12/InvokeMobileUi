package cc.vastsea.zrll.invokemobileui.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.i18n.localized
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.retry
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Photos
import io.github.suqi8.coui.kmp.theme.COUITheme

@Composable
internal fun GalleryNotice(message: UiMessage, retry: (() -> Unit)? = null, busy: Boolean = false) {
    Box(Modifier.fillMaxWidth().heightIn(min = 140.dp).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (busy) CircularProgressIndicator()
            else Icon(COUIIcons.Photos, contentDescription = null, tint = COUITheme.colorScheme.labelSecondary)
            if (retry == null) Text(message.localized(), color = COUITheme.colorScheme.labelSecondary)
            else {
                FormMessage(message, error = true)
                Button(onClick = retry) { Text(stringResource(Res.string.retry)) }
            }
        }
    }
}
