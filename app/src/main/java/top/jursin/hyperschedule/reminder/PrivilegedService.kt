package top.jursin.hyperschedule.reminder

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import android.os.ParcelFileDescriptor
import rikka.shizuku.Shizuku
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.ui.util.L10n
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 以 shell 身份运行的服务 */
internal object PrivilegedService {

    private const val BIND_TIMEOUT_SECONDS = 8L

    @Volatile
    private var service: IPrivilegedService? = null

    @Volatile
    private var latch = CountDownLatch(1)

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                service = binder?.takeIf { it.pingBinder() }?.let { IPrivilegedService.Stub.asInterface(it) }
                if (service != null) latch.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
                latch = CountDownLatch(1)
            }
        }

    @Synchronized
    fun get(context: Context): IPrivilegedService? {
        service?.takeIf { it.asBinder().pingBinder() }?.let { return it }
        service = null
        ShizukuAccess.init(context)
        if (!ShizukuAccess.hasPermission) {
            AppLog.w("CourseReminder", "Shizuku is not running or the app is not authorized")
            return null
        }
        val args = userServiceArgs(context)
        return runCatching {
            latch = CountDownLatch(1)
            Shizuku.bindUserService(args, connection)
            if (latch.await(BIND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                service
            } else {
                runCatching { Shizuku.unbindUserService(args, connection, true) }
                AppLog.w("CourseReminder", "Binding timed out (${BIND_TIMEOUT_SECONDS}s), Shevery did not start the service process")
                null
            }
        }.getOrElse {
            AppLog.w("CourseReminder", "Failed to bind Shizuku service", it)
            null
        }
    }

    /** `debuggable` 固定 false */
    private fun userServiceArgs(context: Context): Shizuku.UserServiceArgs =
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, PrivilegedServiceImpl::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("privileged")
            .debuggable(false)
}

/** 隐藏 API 只能按名字反射拿，$$ 让 $ 不被当成插值前缀 */
internal const val CONNECTIVITY_STUB_CLASS = $$"android.net.IConnectivityManager$Stub"

/** 由 Shizuku 以 shell 身份拉起的服务实现 */
class PrivilegedServiceImpl : IPrivilegedService.Stub() {

    /** 收下 APK 后交给 pm 安装，返回 pm 的输出，含 Success 即成功 */
    override fun installApk(source: ParcelFileDescriptor): String {
        val temp = File("/data/local/tmp/hyperschedule-update.apk")
        return runCatching {
                ParcelFileDescriptor.AutoCloseInputStream(source).use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                }
                val process =
                    ProcessBuilder("/system/bin/pm", "install", "-r", temp.absolutePath)
                        .redirectErrorStream(true)
                        .start()
                process.inputStream.bufferedReader().readText().also { process.waitFor() }
            }
            .getOrElse { it.message ?: L10n.get(R.string.install_failed) }
            .also { temp.delete() }
    }

    /** shell 侧不受隐藏 API 限制，防火墙只能靠反射调 */
    @SuppressLint("PrivateApi")
    override fun setPackageNetworkingEnabled(uid: Int, enabled: Boolean): Boolean {
        val binder =
            Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, "connectivity") as? IBinder ?: return false
        return applyUidFirewallRule(binder, uid, enabled)
    }
}
