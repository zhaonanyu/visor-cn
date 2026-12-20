# 调研与待办 · 用眼镜 Action 键切换手机媒体输出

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

## 技术调研

### 按键事件从哪里来

原版 Visor 继续管理配对和眼镜连接，Visor CN 通过 Visor Kit 接收按键事件并向手机请求切换输出。首选方案不改眼镜固件，不需要 Root 或额外的自动化应用。

[Visor 3.6.1 的 KitRoutes.kt](https://github.com/macedonga/visor/blob/v3.6.1/app/src/main/kotlin/com/macedonga/visor/outside/KitRoutes.kt) 将 `LONG_PRESS_UP` 映射到 `LONG_RELEASE`。[Visor Kit 0.1.3 的 Inputs.kt](https://github.com/macedonga/visor-kit/blob/v0.1.3/protocol/src/main/kotlin/com/macedonga/visor/kit/protocol/Inputs.kt) 定义了对应的消息字段。计划在**长按后松开**时切换一次，忽略短按和超长按。订阅事件未必会阻止原版 Visor 执行已有的长按动作，需要单独测试 Meta AI 是否同时被唤起。

### 方案 A · 使用 Android 原生媒体路由

核心问题是当音乐由其他应用播放时，ColorOS 是否允许 Visor CN 在锁屏和后台切换它的实际输出。先用独立的测试按钮验证，排除眼镜按键和后台订阅带来的干扰。

1. **检查授权。** [AOSP 的 MediaRouter2ServiceImpl](https://github.com/aosp-mirror/platform_frameworks_base/blob/main/services/core/java/com/android/server/media/MediaRouter2ServiceImpl.java) 中，`checkCallerHasSystemRoutingPermissions` 接受同时拥有 `BLUETOOTH_CONNECT` 和 `BLUETOOTH_SCAN` 的调用方。只在用户开启功能时请求「附近的设备」授权。通过这项权限检查仍需验证厂商系统实际允许的操作。
2. **列出可选设备。** 从 [MediaRouter2](https://developer.android.com/reference/android/media/MediaRouter2) 获取系统控制器，用 `getSelectedRoutes()` 看当前输出，用 [getTransferableRoutes()](https://developer.android.com/reference/android/media/MediaRouter2.RoutingController#getTransferableRoutes()) 看当前会话能转到哪些设备。后者从 API 35 才可用。先在 Android 17 验证，Android 13、14 需要单独处理兼容性。配对过的设备可能已经离线，车载音响也可能使用蓝牙音频协议。
3. **请求并核实切换。** 调用 `transferTo(target)` 后，结合传输结果回调、系统选中路由和 `AudioManager.getAudioDevicesForAttributes` 检查结果。以其他播放器的实际出声位置为验收依据。失败或超时后保留实际状态并提示原因，避免反复请求。再次长按时按当时的耳机连接情况选择返回目标。

### 备选方案与限制

| 方案 | 何时考虑 | 限制 |
| --- | --- | --- |
| B · Shizuku | 原生接口缺少目标路由或拒绝切换时，先验证 ADB Shell 权限能否解决同一问题 | 尚未验证。需额外安装和授权。按 [Shizuku 使用手册](https://shizuku.rikka.app/guide/setup/)，通过无线调试启动时每次重启手机后都要重新启动服务。暂不引入依赖。 |
| C · 系统输出选择器 | 无法自动切换时，在 Visor CN 界面提供手动入口 | [showSystemOutputSwitcher()](https://developer.android.com/reference/android/media/MediaRouter2#showSystemOutputSwitcher()) 从 API 34 可用，要求应用在前台可见。后台请求可能被忽略，无法保证锁屏长按直接弹窗。 |

### 后台运行与隐私

- 开启功能后监听按键、设备连接、媒体输出及通话模式变化。合并短时间内的重复通知，目标已经选中时不再请求。关闭功能后注销相关回调。无需定时轮询或持续主动扫描，实际耗电待测。
- 微信朗读前确认眼镜是唯一媒体输出。输出变化或无法确认时停止朗读，防止消息从扬声器播放。以后可单独评估临时切换到眼镜、朗读后恢复原输出，首轮测试不自动切换来读消息。
- 通话期间暂停自动切换。高德语音、Hey Meta、拍照和录像需回归测试，分别记录是否正常和语音从哪里播放。

## 真机实验记录

先独立验证按键和媒体输出，再接入自动选择逻辑，测试后台与锁屏。记录系统和应用版本、操作顺序、可选设备类型、实际输出和失败现象即可。

| 实验 | 操作 | 通过条件 | 结果 |
| --- | --- | --- | --- |
| 按键 | 对比原版长按绑定开启和关闭两种情况，分别短按、长按并松开、超长按 | 每次普通长按只收到一次目标事件，能避免同时唤起 Meta AI | 待测 |
| 媒体输出 | 让第三方应用持续播放音乐，用手机测试按钮依次切到扬声器、眼镜、耳机，再切回 | 每一步的实际声音与目标一致，眼镜保持连接 | 待测 |
| 后台与锁屏 | 将 Visor CN 退到后台，再锁屏，重复长按、耳机接入和断开操作 | 无需打开应用，输出符合上表，切换后不会反复跳回 | 待测 |

## 开发与验证清单

1. [ ] 备好眼镜、蓝牙耳机和 Android 测试机。记下原版 Visor 的长按绑定。先用低音量、无隐私的音乐测试，不用真实通知。
2. [ ] 在 `src/Home.java` 增加可选开关和授权入口。保留现有 `state`、`voice`、`assistant`，开启后追加 `inputs`。在 `src/Bridge.java` 授权成功后用独立订阅 ID 监听 `glasses.inputs`，过滤 `{"sources":["action_button"]}`。只处理 `source=action_button` 且 `action=long_release`，一次长按只触发一次。检查锁屏、重连和重复订阅。
3. [ ] 先通过界面计数确认真机能收到事件。原版 Visor 可能同时触发 Meta AI。确认收到后再尝试将原版「设置 → 控制 → 长按操作按钮」改为关闭，复测事件是否仍到达。若事件消失，恢复原绑定并记录限制。
4. [ ] 按方案 A 完成媒体输出实验，将按键和音频实验结果填入表格。
5. [ ] 若系统隐藏路由或拒绝转移，区分权限、设备连接和后台限制，再评估方案 B 或 C。不要用通话路由或只改变应用自身播放设备来代替全局媒体切换。
6. [ ] 将选择规则写成可独立测试的函数，在 `test/Checks.java` 覆盖上表。仅考虑已连接的可用输出，复用 `Rules.meta()` 识别眼镜。按键、连接和输出变化通过回调处理，避免轮询和反复切换。关闭功能后撤销监听。
7. [ ] 复测表中场景、两种连接顺序、眼镜重连、锁屏、通话结束和权限撤销。验证高德仍可启动，微信只在确认眼镜为唯一媒体输出时朗读，切走时立即停止。通过后再更新 README 的权限、兼容性和使用步骤。

## 换电脑继续

打开仓库根目录，按 [README 的构建说明](../README.md#从源码构建) 配置环境并运行 `./build.ps1`。覆盖安装需要与已安装版本相同的签名。换机后不要用新生成的密钥覆盖安装，也不要为了测试直接卸载已有版本。签名材料、设备标识、通知正文、个人路径均不入库。
