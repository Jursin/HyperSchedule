package top.jursin.hyperschedule.reminder

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.provider.Settings
import androidx.core.net.toUri
import com.hamondev.shevery.api.SheveryPrivilege
import com.hamondev.shevery.api.SheveryProvider
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import top.jursin.hyperschedule.data.local.AppLog


/** 防火墙链编号与规则值取自 ConnectivityManager 的内部常量 */

class AppSheveryProvider : SheveryProvider() {
    override fun onCreate(): Boolean = true
}

/** Shizuku 系服务的接入状态与授权 */
internal object ShizukuAccess {

    /** 优先 Shevery，装了原版 Shizuku 也认 */
    private const val SHEVERY_PACKAGE = "com.hamondev.shevery"
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private val MANAGER_PACKAGES = listOf(SHEVERY_PACKAGE, SHIZUKU_PACKAGE)

    private const val REQUEST_CODE = 0x5A1

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var shevery = false

    @Volatile
    private var managerChecked = false

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (!managerChecked) {
            managerChecked = true
            shevery = isInstalled(app, SHEVERY_PACKAGE)
        }
    }

    /** 界面上显示的管理器名 */
    val managerName: String
        get() = if (shevery) "Shevery" else "Shizuku"

    /** 服务 binder 是否已经送到本进程 */
    val isRunning: Boolean
        get() = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    val hasPermission: Boolean
        get() =
            isRunning &&
                runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                    .getOrDefault(false)

    private fun isInstalled(context: Context, packageName: String): Boolean =
        runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess

    /** 已安装的管理器包名，服务没起时靠它把用户领过去 */
    private fun managerPackage(context: Context): String? =
        MANAGER_PACKAGES.firstOrNull { isInstalled(context, it) }

    fun openManager(context: Context) {
        val packageName = managerPackage(context) ?: return
        val launch =
            context.packageManager.getLaunchIntentForPackage(packageName)
                ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:$packageName".toUri())
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(launch) }
    }

    /** 请求授权，结果通过 [onResult] 异步回来 */
    fun requestPermission(onResult: (Boolean) -> Unit) {
        appContext?.let { init(it) }
        if (!isRunning) return onResult(false)
        if (hasPermission) return onResult(true)
        val first = synchronized(pending) { pending.add(onResult); pending.size == 1 }
        if (!first) return
        Shizuku.addRequestPermissionResultListener(resultListener)
        runCatching {
                // 原生通道的授权结果会同步回 Shizuku 门面，所以监听器只用挂一套
                if (shevery) SheveryPrivilege.requestPermission(REQUEST_CODE)
                else Shizuku.requestPermission(REQUEST_CODE)
            }
            .recoverCatching { Shizuku.requestPermission(REQUEST_CODE) }
            .onFailure {
                Shizuku.removeRequestPermissionResultListener(resultListener)
                deliver(false)
            }
    }

    /** 先挂上「binder 到达」监听，等它到了再弹授权框 */
    fun requestPermissionWhenReady(onResult: (Boolean) -> Unit) {
        appContext?.let { init(it) }
        if (isRunning) return requestPermission(onResult)
        val listener =
            object : Shizuku.OnBinderReceivedListener {
                override fun onBinderReceived() {
                    Shizuku.removeBinderReceivedListener(this)
                    requestPermission(onResult)
                }
            }
        Shizuku.addBinderReceivedListener(listener)
        // 注册前 binder 可能刚好送进来，补一次判断
        if (isRunning) {
            Shizuku.removeBinderReceivedListener(listener)
            requestPermission(onResult)
        }
    }

    private val pending = mutableListOf<(Boolean) -> Unit>()

    private val resultListener =
        object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != REQUEST_CODE) return
                Shizuku.removeRequestPermissionResultListener(this)
                deliver(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }

    private fun deliver(granted: Boolean) {
        val callbacks = synchronized(pending) { pending.toList().also { pending.clear() } }
        callbacks.forEach { it(granted) }
    }
}

/** 反射拿 connectivity 的 Stub 并下发 uid 防火墙规则，[binder] 由调用方按运行身份取好 */
@SuppressLint("PrivateApi")
internal fun applyUidFirewallRule(
    binder: Any,
    uid: Int,
    enabled: Boolean,
): Boolean =
    runCatching {
        val manager =
            Class.forName(CONNECTIVITY_STUB_CLASS)
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, binder) ?: return@runCatching false
        manager.javaClass
            .getMethod("setFirewallChainEnabled", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
            .invoke(manager, 9, true)
        manager.javaClass
            .getMethod(
                "setUidFirewallRule",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            )
            .invoke(manager, 9, uid, if (enabled) 0 else 2)
        true
    }.getOrElse {
        AppLog.w("CourseReminder", "Failed to switch network for uid=$uid", it)
        false
    }

/** 发岛绕行，临时切断「小米服务框架」的网络，让系统侧校验连不上网 */
internal object ShizukuBypass {

    private const val XMSF_PACKAGE = "com.xiaomi.xmsf"
    private const val RESTORE_DELAY_MILLIS = 100L

    /** 断网 → [block] → 恢复，返回是否真的断过网 */
    @Synchronized
    fun withBypass(context: Context, block: () -> Unit): Boolean {
        if (!ShizukuAccess.hasPermission || !setXmsfNetwork(context, enabled = false)) {
            block()
            return false
        }
        return try {
            block()
            // 给系统一点时间读完通知再恢复，太早恢复等于没断
            Thread.sleep(RESTORE_DELAY_MILLIS)
            true
        } finally {
            setXmsfNetwork(context, enabled = true)
        }
    }

    /** 优先经 [PrivilegedService] 调用，服务不可用时退回应用内反射 */
    private fun setXmsfNetwork(context: Context, enabled: Boolean): Boolean {
        val uid =
            runCatching { context.packageManager.getPackageUid(XMSF_PACKAGE, 0) }
                .onFailure { AppLog.w("CourseReminder", "Failed to get uid for $XMSF_PACKAGE", it) }
                .getOrNull() ?: return false
        val service = PrivilegedService.get(context)
        if (service != null) {
            val viaService = runCatching { service.setPackageNetworkingEnabled(uid, enabled) }
            if (viaService.getOrNull() == true) return true
            AppLog.w("CourseReminder", "Failed to switch network in service for uid=$uid", viaService.exceptionOrNull())
        }
        return setXmsfNetworkInProcess(uid, enabled)
    }

    /** 应用内直连，用 Shizuku 的 binder 包装换成 shell 身份再发出去 */
    private fun setXmsfNetworkInProcess(uid: Int, enabled: Boolean): Boolean {
        val service = SystemServiceHelper.getSystemService("connectivity") ?: return false
        return applyUidFirewallRule(ShizukuBinderWrapper(service), uid, enabled)
    }
}
