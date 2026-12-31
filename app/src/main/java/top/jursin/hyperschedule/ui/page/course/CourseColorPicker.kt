package top.jursin.hyperschedule.ui.page.course

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.CardInsidePadding
import top.jursin.hyperschedule.theme.courseColorAt
import top.jursin.hyperschedule.theme.opaqueArgb
import top.jursin.hyperschedule.theme.rememberCoursePalette
import top.jursin.hyperschedule.theme.subtleFillColor
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Background
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SinkFeedback

private val InfoIconSize = 22.dp

@Composable
internal fun ColorCard(
    colorInt: Int?,
    colorArgb: Int?,
    isDark: Boolean,
    onPick: (index: Int, argb: Int?) -> Unit,
    onPickCustom: () -> Unit,
) {
    val palette = rememberCoursePalette(isDark)
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardCornerRadius,
        insideMargin = PaddingValues(top = 14.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = CardInsidePadding, end = CardInsidePadding, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FieldIcon(MiuixIcons.Symbol.Background.toImageVector(weight = SymbolWeights.Medium), InfoIconSize)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = L10n.get(R.string.course_colors),
                style = MiuixTheme.textStyles.headline1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
        val totalItems = Course.COLOR_COUNT + 1
        val rowsCount = (totalItems + PaletteColumns - 1) / PaletteColumns
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // 宽屏下靠格子内边距把色块压在上限内，格子仍均匀铺满
            val slot =
                (maxWidth - PaletteEdge * 2 - PaletteCellSpacing * (PaletteColumns - 1)) / PaletteColumns
            val inset = ((slot - 46.dp) / 2).coerceAtLeast(CellInset)
            Column {
                for (row in 0 until rowsCount) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(start = PaletteEdge, end = PaletteEdge, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(PaletteCellSpacing),
                    ) {
                        for (col in 0 until PaletteColumns) {
                            val index = row * PaletteColumns + col
                            if (index < Course.COLOR_COUNT) {
                                ColorCell(
                                    color = courseColorAt(index, palette),
                                    selected = colorArgb == null && colorInt == index,
                                    isDark = isDark,
                                    tooltipText = "${index + 1}",
                                    inset = inset,
                                    onClick = { onPick(index, null) },
                                    modifier = Modifier.weight(1f),
                                )
                            } else if (index == Course.COLOR_COUNT) {
                                ColorCell(
                                    color = if (colorArgb != null) Color(opaqueArgb(colorArgb)) else null,
                                    selected = colorArgb != null,
                                    isDark = isDark,
                                    tooltipText = L10n.get(R.string.custom),
                                    inset = inset,
                                    onClick = onPickCustom,
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 13 个色 + 1 个自定义正好两整行 */
private const val PaletteColumns = 7
private val PaletteEdge = 8.dp
private val PaletteCellSpacing = 6.dp

/** 颜色格之间再让出一点，格子才不会顶满 */
private val CellInset = 2.5.dp

private val BorderWidth = 2.dp

/** 色块圆角取外轮廓圆角减去描边宽与间隙，两者同心 */
private val CellCornerRadius = 10.dp

/** 颜色格，内部填基础色，选中时外圈主题色描边 */
@Composable
internal fun ColorCell(
    color: Color?,
    selected: Boolean,
    isDark: Boolean,
    tooltipText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inset: Dp = CellInset,
) {
    val borderAlpha = if (selected) 1f else 0f
    val ringSpace = BorderWidth + 2.dp
    TooltipBox(text = tooltipText, modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .padding(inset)
                    .aspectRatio(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = remember { SinkFeedback() },
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .squircleBorder(
                            width = BorderWidth,
                            color = MiuixTheme.colorScheme.primary.copy(alpha = borderAlpha),
                            cornerRadius = CellCornerRadius,
                        )
                        .padding(ringSpace)
                        .squircleClip(CellCornerRadius - ringSpace)
                        .background(
                            when {
                                color != null -> color
                                isDark -> subtleFillColor()
                                else -> MiuixTheme.colorScheme.surface
                            }
                        ),
                contentAlignment = Alignment.Center,
            ) {
                if (color == null) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                        contentDescription = L10n.get(R.string.custom_color),
                        modifier = Modifier.size(16.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}
