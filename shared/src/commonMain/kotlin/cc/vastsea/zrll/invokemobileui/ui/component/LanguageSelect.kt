package cc.vastsea.zrll.invokemobileui.ui.component

import androidx.compose.runtime.Composable
import cc.vastsea.zrll.invokemobileui.i18n.AppLanguage
import cc.vastsea.zrll.invokemobileui.i18n.LocalLanguagePreference
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.follow_system
import invokemobileui.shared.generated.resources.language
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference

@Composable
internal fun LanguageSelect() {
    val preference = checkNotNull(LocalLanguagePreference.current)
    val languages = AppLanguage.entries
    val systemLabel = stringResource(Res.string.follow_system)
    OverlayDropdownPreference(
        title = stringResource(Res.string.language),
        items = languages.map {
            when (it) {
                AppLanguage.System -> systemLabel
                AppLanguage.SimplifiedChinese -> "简体中文"
                AppLanguage.English -> "English"
            }
        },
        selectedIndex = languages.indexOf(preference.selected),
        onSelectedIndexChange = { preference.select(languages[it]) },
    )
}
