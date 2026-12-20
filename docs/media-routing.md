# 待办 · 用眼镜 Action 键切换手机媒体输出

基线为 Visor CN v1.4.1（`b2aaa9d`）。目前只核对了源码和接口，尚未实现、安装或实测媒体切换。高德导航和微信朗读已有实现。下一步先验证按键和系统音频切换这两个条件，再接入自动选择逻辑。

## 期望行为

适用于无屏 Ray-Ban Meta。目标是手机上其他应用播放的媒体，包括音乐和视频。暂时保留电话、通话麦克风、闹钟及语音助手的原有行为。

| 眼镜已连接时 | 默认输出 | 第一次长按 Action 键并松开 | 再次长按并松开 |
| --- | --- | --- | --- |
| 只有眼镜 | 手机扬声器 | 眼镜 | 手机扬声器 |
| 另有已连接的蓝牙耳机 | 蓝牙耳机 | 眼镜 | 蓝牙耳机 |
| 手动切到眼镜后接入耳机 | 手机扬声器 | 眼镜，接入耳机后仍保持 | 蓝牙耳机 |
| 手动切到眼镜后断开耳机 | 蓝牙耳机 | 眼镜，断开耳机后仍保持 | 手机扬声器 |

建议在眼镜实际断开时清除手动选择，重新连接从默认模式开始。默认模式下耳机接入或断开时重新选择。眼镜不在场时交给系统。对有线、USB、投屏、车机等未约定的场景，先避免抢占路由。

## 接手顺序

1. [ ] 备好眼镜、蓝牙耳机和 Android 测试机。记下原版 Visor 的长按绑定。先用低音量、无隐私的音乐测试，不用真实通知。
2. [ ] 在 `src/Home.java` 增加可选开关和授权入口。保留现有 `state`、`voice`、`assistant`，开启后追加 `inputs`。在 `src/Bridge.java` 授权成功后用独立订阅 ID 监听 `glasses.inputs`，过滤 `{"sources":["action_button"]}`。只处理 `source=action_button` 且 `action=long_release`，一次长按只触发一次。检查锁屏、重连和重复订阅。
3. [ ] 先通过界面计数确认真机能收到事件。原版 Visor 可能同时触发 Meta AI。确认收到后再尝试将原版「设置 → 控制 → 长按操作按钮」改为关闭，复测事件是否仍到达。若事件消失，恢复原绑定并记录限制。
4. [ ] 独立验证 Android 是否允许切换其他应用的媒体输出。先尝试 Android 的 `MediaRouter2`、`getSystemController()`、`getSelectedRoutes()`、`getTransferableRoutes()` 和 `transferTo()`。核对附近设备授权（`BLUETOOTH_CONNECT`、`BLUETOOTH_SCAN`）及 ColorOS 实际暴露的路由。确认能在系统扬声器、眼镜、耳机之间来回切换。用系统路由回调、`AudioManager.getAudioDevicesForAttributes` 和实际听感核实。仅调用成功不能判定切换成功。
5. [ ] 若系统隐藏路由或拒绝转移，明确显示限制并提供系统输出选择器作为手动备选。记录哪些场景失败。不要用通话路由或只改变应用自身播放设备来代替全局媒体切换。
6. [ ] 将选择规则写成可独立测试的函数，在 `test/Checks.java` 覆盖上表。仅考虑已连接的可用输出，复用 `Rules.meta()` 识别眼镜。按键、连接和输出变化通过回调处理，避免轮询和反复切换。关闭功能后撤销监听。
7. [ ] 复测表中场景、两种连接顺序、眼镜重连、锁屏、通话结束和权限撤销。验证高德仍可启动，微信只在确认眼镜为唯一媒体输出时朗读，切走时立即停止。通过后再更新 README 的权限、兼容性和使用步骤。

## 换电脑继续

打开仓库根目录，按 [README 的构建说明](../README.md#从源码构建) 配置环境并运行 `./build.ps1`。覆盖安装需要与已安装版本相同的签名。换机后不要用新生成的密钥覆盖安装，也不要为了测试直接卸载已有版本。签名材料、设备标识、通知正文、个人路径均不入库。

## 接口依据

- [Visor 3.6.1 的 KitRoutes.kt](https://github.com/macedonga/visor/blob/v3.6.1/app/src/main/kotlin/com/macedonga/visor/outside/KitRoutes.kt) 将 `LONG_PRESS_UP` 映射到 `LONG_RELEASE`。订阅事件是否与原按键动作冲突需实测。
- [Visor Kit 0.1.3 的 Inputs.kt](https://github.com/macedonga/visor-kit/blob/v0.1.3/protocol/src/main/kotlin/com/macedonga/visor/kit/protocol/Inputs.kt) 定义了输入来源和动作。
- [Android MediaRouter2](https://developer.android.com/reference/android/media/MediaRouter2) 和 [AOSP MediaRouter2ServiceImpl](https://github.com/aosp-mirror/platform_frameworks_base/blob/main/services/core/java/com/android/server/media/MediaRouter2ServiceImpl.java) 可作为验证系统路由能力的起点。厂商系统行为需要真机确认。
