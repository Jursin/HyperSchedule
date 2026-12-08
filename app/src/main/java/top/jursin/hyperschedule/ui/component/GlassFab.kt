package top.jursin.hyperschedule.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import top.jursin.hyperschedule.ui.effect.LocalFabBackdrop
import top.jursin.hyperschedule.ui.effect.glassStyle
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassColorLayer
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun GlassFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
    backdrop: Backdrop? = LocalFabBackdrop.current,
    tooltip: String? = null,
    content: @Composable () -> Unit,
) {
    val fab: @Composable () -> Unit = {
        GlassFloatingActionButton(
            onClick = onClick,
            modifier = modifier,
            backdrop = backdrop,
            material = glassFabMaterial(color),
            style = glassStyle(),
            fill = color,
            content = content,
        )
    }
    if (tooltip == null) fab() else TooltipBox(text = tooltip) { fab() }
}

/** 取按钮默认材质，首层填入给定颜色 */
@Composable
private fun glassFabMaterial(color: Color): GlassMaterial {
    val base = GlassTopAppBarDefaults.buttonMaterial()
    return remember(base, color) {
        base.copy(
            first = GlassColorLayer(color.copy(alpha = 0.92f), GlassColorBlendMode.SrcOver),
            second = null,
            third = null,
        )
    }
}
