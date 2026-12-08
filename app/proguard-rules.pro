# 项目专用 R8 规则

# Shizuku
# api 侧靠反射调用（Class.forName），类名与成员都不能改
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
# Shevery 原生通道
-keep class com.hamondev.shevery.** { *; }
-dontwarn com.hamondev.shevery.**
# 服务实现由 Shizuku 在 shell 进程里按类名反射实例化；AIDL 接口要保留 Binder 协议
-keep class top.jursin.hyperschedule.reminder.IPrivilegedService { *; }
-keep class top.jursin.hyperschedule.reminder.PrivilegedServiceImpl { <init>(); }

# WebView 教务脚本桥：方法由 JS 按名调用，混淆后名字必须保持不变
-keepclassmembers class top.jursin.hyperschedule.ui.page.transfer.EduWebBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class top.jursin.hyperschedule.ui.page.transfer.EduPostBridge {
    @android.webkit.JavascriptInterface <methods>;
}
