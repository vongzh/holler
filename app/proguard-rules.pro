# Holler 混淆规则

# app_process 入口类：通过 shell 以高权限调用，类名/方法名不能被混淆
-keep class com.vongzh.holler.audio.shell.DeviceProbe { *; }

# 广播接收器：系统按清单里的类名实例化，混淆后需保留
-keep class com.vongzh.holler.audio.HollerCommandReceiver { *; }
-keep class com.vongzh.holler.audio.BootReceiver { *; }

# 前台服务（含 audio.media.HollerMediaService）：由系统按清单类名实例化
-keep class com.vongzh.holler.audio.**Service { *; }
