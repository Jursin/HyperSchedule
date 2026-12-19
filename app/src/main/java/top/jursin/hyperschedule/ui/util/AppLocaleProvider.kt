package top.jursin.hyperschedule.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect

@Composable
fun AppLocaleProvider(
    localeTag: String?,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalAppLocale provides localeTag) {
        LaunchedEffect(localeTag) { L10n.refresh() }
        content()
    }
}
