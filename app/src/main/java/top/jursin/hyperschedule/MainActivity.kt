package top.jursin.hyperschedule

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import top.jursin.hyperschedule.data.backup.BackupAuto
import top.jursin.hyperschedule.data.local.ThemeMode
import top.jursin.hyperschedule.data.local.WallpaperStore
import top.jursin.hyperschedule.reminder.ReminderScheduler
import top.jursin.hyperschedule.reminder.ShizukuAccess
import top.jursin.hyperschedule.theme.AppTheme
import top.jursin.hyperschedule.ui.navigation.MainScaffold
import top.jursin.hyperschedule.ui.navigation.RootOverlayHost
import top.jursin.hyperschedule.ui.page.settings.UpdateDialogs
import top.jursin.hyperschedule.ui.util.AppLocaleProvider
import top.jursin.hyperschedule.update.AppForeground
import top.jursin.hyperschedule.update.proxyPrefix
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds

class MainActivity : ComponentActivity() {
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ShizukuAccess.init(applicationContext)
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT))
        window.isNavigationBarContrastEnforced = false
        val graph = (application as HyperScheduleApp).graph
        setContent {
            CompositionLocalProvider(LocalAppGraph provides graph) {
                val store = graph.settings
                val settings = store.state
                val isDark = settings.themeMode.resolveIsDark(isSystemInDarkTheme())
                DisposableEffect(settings.themeMode, isDark) {
                    applySystemBarStyle(settings.themeMode, isDark)
                    onDispose { }
                }
                val updateController = graph.update
                val lifecycleOwner = LocalLifecycleOwner.current
                // 授权回来后补一次对账，已发的通知才能补全
                var hadPrivilege by remember { mutableStateOf(ShizukuAccess.hasPermission) }
                DisposableEffect(lifecycleOwner) {
                    val observer =
                        LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_RESUME -> {
                                    AppForeground.resumed = true
                                    updateController.onAppResumed()
                                    val granted = ShizukuAccess.hasPermission
                                    if (granted && !hadPrivilege) {
                                        ReminderScheduler.resync(applicationContext)
                                    }
                                    hadPrivilege = granted
                                }

                                Lifecycle.Event.ON_STOP -> AppForeground.resumed = false
                                else -> Unit
                            }
                        }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                LaunchedEffect(Unit) {
                    val today = LocalDate.now().toString()
                    if (!settings.checkUpdateOnStart || settings.lastUpdateCheck == today) return@LaunchedEffect
                    delay(1500.milliseconds)
                    // 这个门禁只管静默检查，手动检查不受限制
                    store.update { it.copy(lastUpdateCheck = today) }
                    updateController.checkForUpdate(
                        settings.acceptPrerelease,
                        proxyPrefix(settings.updateSource),
                        silent = true,
                    )
                }
                LaunchedEffect(Unit) {
                    AppMessages.messages.collect { text ->
                        Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
                    }
                }
                // 启动后跑一次自动备份
                LaunchedEffect(Unit) {
                    BackupAuto.runIfNeeded(applicationContext, store, graph.backup)
                }
                AppTheme(settings = settings) {
                    AppLocaleProvider(localeTag = settings.appLanguage) {
                        RootOverlayHost {
                            MainScaffold(
                                appBlur = settings.blur,
                                predictiveBackEnabled = settings.predictiveBack,
                                initialPage = settings.launchPage,
                                wallpaper = settings.wallpaper,
                                wallpaperBlur = settings.wallpaperBlur,
                                // 裁剪页存好图后把设置指向新文件，这时才能删旧图
                                onWallpaperSaved = { path ->
                                    store.update { it.copy(wallpaper = path) }
                                    WallpaperStore.prune(applicationContext, path)
                                },
                            )
                            UpdateDialogs(updateController, settings.blur)
                        }
                    }
                }
            }
        }
    }

    private fun applySystemBarStyle(mode: ThemeMode, isDark: Boolean) {
        val style =
            when (mode) {
                ThemeMode.Light -> SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                ThemeMode.Dark -> SystemBarStyle.dark(Color.TRANSPARENT)
                ThemeMode.System -> SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
            }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        fun enforceAppearance() {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
        enforceAppearance()
        window.decorView.post { enforceAppearance() }
    }
}
