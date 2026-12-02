package top.jursin.hyperschedule.ui.page.transfer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.data.importer.edu.Adapter
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.SheetMaxHeight
import top.jursin.hyperschedule.theme.sheetCardColor
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.HintText
import top.jursin.hyperschedule.ui.component.SheetScaffold
import top.jursin.hyperschedule.ui.component.SheetScrollColumn
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.jursin.hyperschedule.data.importer.edu.School as EduSchool

/** 通用工具进入前填网址，留空禁用确定 */
@Composable
internal fun UrlInputDialog(
    appBlur: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val urlInput = rememberTextFieldState()
    ConfirmDialog(
        title = "输入网址",
        message = "请输入要访问的学校教务系统网址",
        appBlur = appBlur,
        confirmEnabled = urlInput.text.isNotBlank(),
        onDismiss = onDismiss,
        onConfirm = { onConfirm(urlInput.text.toString().trim()) },
    ) {
        GlassTextField(
            state = urlInput,
            label = "网址",
            useLabelAsPlaceholder = true,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 适配器抽屉，点一个适配器进入网页导入 */
@Composable
internal fun AdapterSheet(
    school: EduSchool,
    show: Boolean,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpen: (Adapter) -> Unit,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val adapters = school.adapters.filter { it.id !in ShareToolIds }

    SheetScaffold(
        title = school.name,
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
        endAction = {
            TooltipBox(text = if (favorite) "取消收藏" else "收藏学校") {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        painter = rememberSymbolPainter(if (favorite) MiuixIcons.Symbol.FavoritesFill else MiuixIcons.Symbol.Favorites),
                        contentDescription = if (favorite) "取消收藏" else "收藏学校",
                        modifier = Modifier.size(24.dp),
                        tint = if (favorite) Color.Unspecified else MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    ) { innerPadding ->
        if (adapters.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(innerPadding).padding(vertical = 56.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "该学校暂无可用方案",
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        } else {
            SheetScrollColumn(maxHeight = SheetMaxHeight, contentPadding = innerPadding) {
                adapters.forEach { adapter -> AdapterCard(adapter) { onOpen(adapter) } }
            }
        }
    }
}

/** 适配器卡片，名称、分类、描述与贡献者 */
@Composable
internal fun AdapterCard(adapter: Adapter, onClick: () -> Unit) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CardCornerRadius))
                .clickable(onClick = onClick),
        cornerRadius = CardCornerRadius,
        insideMargin = PaddingValues(0.dp),
        colors =
            CardDefaults.defaultColors(
                color = sheetCardColor(),
                contentColor = MiuixTheme.colorScheme.onSurface,
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = adapter.name,
                    style = MiuixTheme.textStyles.headline1,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = adapter.categoryLabel(),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = adapter.description.ifBlank { "暂无描述" },
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
            if (adapter.maintainer.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Contacts),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "贡献者：${adapter.maintainer}",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

private fun Adapter.categoryLabel(): String =
    when (category) {
        Adapter.BACHELOR -> "本科"
        Adapter.POSTGRADUATE -> "研究生"
        Adapter.TOOL -> "通用工具"
        else -> "其他"
    }

@Composable
internal fun SchoolItem(
    school: EduSchool,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 70.dp)
                .clip(RoundedCornerShape(CardCornerRadius))
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onClick()
                }
                .padding(horizontal = 28.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = school.name,
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** 居中的提示，用于加载中与空列表 */
@Composable
internal fun LoadingHint(
    text: String,
    showProgress: Boolean = false,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (showProgress) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
            }
            HintText(
                text = text,
                style = MiuixTheme.textStyles.body1,
                textAlign = TextAlign.Center,
            )
        }
    }
}
