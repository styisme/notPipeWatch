-keep class io.github.gohoski.notpipe.** { *; }

# 播放器（移植自哔哩终端）：JNI 按名字找 native 方法，混淆掉就注册不上
-keep class tv.danmaku.ijk.media.player.** { *; }
-dontwarn tv.danmaku.ijk.media.player.**
-keep class io.github.gohoski.watchplayer.** { *; }
-keepclassmembers class io.github.gohoski.watchplayer.** { *; }
