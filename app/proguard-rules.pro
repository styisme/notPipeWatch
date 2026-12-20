-keep class io.github.gohoski.notpipe.** { *; }

# 播放器（移植自哔哩终端）：JNI 按名字找 native 方法，混淆掉就注册不上
-keep class tv.danmaku.ijk.media.player.** { *; }
-dontwarn tv.danmaku.ijk.media.player.**
-keep class io.github.gohoski.watchplayer.** { *; }
-keepclassmembers class io.github.gohoski.watchplayer.** { *; }

# 手表 UI 库：布局里的 uikit 控件由 LayoutInflater 反射按类名创建，
# 类名被混淆或裁掉都会变成 InflateException（一进页面就闪退）
-keep class org.uikit.** { *; }
-keepclassmembers class org.uikit.** { *; }
-dontwarn org.uikit.**
