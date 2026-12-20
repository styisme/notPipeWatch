# 播放器随 AAR 一起带上的保留规则（宿主无需再写）
# ijk 的 native 方法由 C 侧按 Java 名注册，被混淆/裁剪后只会静音失败
-keep class tv.danmaku.ijk.media.player.** { *; }
-dontwarn tv.danmaku.ijk.media.player.**
-keep class io.github.gohoski.watchplayer.** { *; }
-keepclassmembers class io.github.gohoski.watchplayer.** { *; }
