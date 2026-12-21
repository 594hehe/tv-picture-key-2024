# TV 画质快捷键（tv-picture-key）

把小米电视遥控器上的「输入源」键改成「画质设置」键：在 HDMI 界面或任意 App 内按下，直接弹出电视的画质设置面板，而不会变成 App 的菜单键，也不会再触发系统自带的输入源提示。

> 已验证设备：小米电视 S Pro Mini LED 2025 85"（`MiTV-MFFU0`，Android 14）。仅适用于小米电视（MiTV）系统。

## 原理

1. 小米电视蓝牙遥控器的「输入源 / TV」键在内核层上报为扫描码 `KEY_GRAVE`（41），遥控器的按键布局把它映射成小米框架的**厂商键值 `317`**（不是标准 `KEYCODE_GRAVE`；标准 `KEYCODE_GRAVE` 也作为回退兼容保留）。系统原生行为是切换到 HDMI 输入源。
2. 本应用通过无障碍服务的**按键事件过滤**（`canRequestFilterKeyEvents`）在按键到达前台应用和系统输入源处理之前拿到该按键（`317` 或 `68`），触发后**消费掉该事件**（返回 `true`），因此不会切换输入源，也不会把按键传给当前 App。
3. 随后发送小米电视设置应用（`com.xiaomi.mitv.settings`）注册的系统广播：

   ```
   com.xiaomi.mitv.settings.DISPLAY_SETTINGS_POPUP
   ```

   该广播由 `com.xiaomi.mitv.settings/.SettingsBroadcastReceiver` 处理（`exported=true`，无需权限），会直接在任意界面上方弹出画质设置面板（亮度、色彩、清晰度、运动补偿、专业设置等）。
4. 弹窗可用返回键关闭，或发送 `com.xiaomi.mitv.settings.DISPLAY_SETTINGS_POPUP_DISMISS`。

## 安装

从 [Releases](../../releases) 下载 `tv-picture-key.apk`，或自行构建（见下文），然后：

```bash
adb install -r tv-picture-key.apk
```

## 启用

1. 在电视应用列表里打开 **TV 画质快捷键**。
2. 点「打开无障碍设置」，在 设置 → 无障碍 中找到 **TV 画质快捷键** 并启用。

推荐再做一步一次性授权（之后应用可以自己恢复无障碍开关，见下文「关机重启后自动恢复」）：

```bash
adb shell pm grant com.dazmeg.tvpicturekey android.permission.WRITE_SECURE_SETTINGS
```

授权后，每次打开本应用时如果发现无障碍服务没开，会自动重新开启（保留其他已启用的无障碍服务）。

也可以用 adb 直接启用（注意：若电视上已有其他无障碍服务，`enabled_accessibility_services` 是冒号分隔的列表，需要追加而不是覆盖）：

```bash
adb shell settings put secure enabled_accessibility_services \
  com.dazmeg.tvpicturekey/com.dazmeg.tvpicturekey.PictureAccessibilityService
adb shell settings put secure accessibility_enabled 1
```

应用主界面会显示服务是否已开启，并提供「桌面按键保护」开关和「测试：打开画质设置 / 关闭画质弹窗」按钮。

## 使用

启用无障碍服务后，直接按遥控器上的「输入源」键即可：

- HDMI 界面：弹出画质设置面板（不再出现输入源提示 toast，也不会切换输入源）。
- 任意 App 内：同样弹出画质设置面板，不会触发 App 菜单。
- 返回键关闭弹窗。

### 桌面按键保护（默认开启）

只要有无障碍服务请求按键过滤，Android 会把服务未消费的按键重新注入输入队列。在小米桌面（`com.mitv.tvhome`）上，这个重新注入的按键抬起事件会被延迟约 300 ms，导致长按连发提前触发，方向键按一次会多跳 1~3 格。

因此应用默认开启「桌面按键保护」：**当小米桌面在前台时临时关闭按键过滤**，桌面方向键恢复正常；离开桌面（进入 App 或 HDMI 输入源）后自动重新开启过滤。代价是：在桌面下按输入源键会恢复系统原生行为（打开输入源面板），不会弹出画质设置。可在应用主界面把该开关关掉，桌面下也保持拦截（但方向键会出现连跳）。

### 关机重启后自动恢复

小米电视的 STR 关机流程会强制停止所有第三方应用（系统只放行云端白名单内的应用），被强停的应用其无障碍服务会被 Android 自动移出启用列表，所以关机再开机后需要重新开启。

- 按上文完成一次 `pm grant` 授权后，**开机后只需打开一次本应用**，它会自动把无障碍服务重新加回启用列表，不需要再进设置手动开。
- 未授权时只能手动在 设置 → 无障碍 中重新开启。
- 由于应用已被系统强停，开机后无法自行启动，因此「打开一次应用」这一步在不 root 的前提下无法省略。

## 构建

不需要 Gradle，只需要 JDK 17 和 Android SDK：

- JDK 17（`JAVA_HOME` 指向 JDK，或 `java` / `javac` / `keytool` 在 `PATH` 中）
- Android SDK：`build-tools;34.0.0` 与 `platforms;android-34`

```bash
# Git Bash / Linux / macOS
export ANDROID_SDK=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk-17
./scripts/build-apk.sh
```

产物为 `dist/tv-picture-key.apk`。首次构建会在 `.keystore/` 下自动生成调试签名密钥（已被 `.gitignore` 忽略）。

## 项目结构

```
app/src/main/
  AndroidManifest.xml
  java/com/dazmeg/tvpicturekey/
    MainActivity.java                 # 状态 / 自动恢复无障碍 / 桌面保护开关 / 测试按钮
    PictureAccessibilityService.java  # 过滤 317 并发送画质广播，桌面下暂停过滤
  res/xml/accessibility_service_config.xml
  res/values/strings.xml
  res/drawable/                       # 图标与 TV banner
scripts/build-apk.sh                  # 无 Gradle 构建脚本
```

## 已知限制

- 仅适用于小米电视系统：依赖 `com.xiaomi.mitv.settings` 的广播 `DISPLAY_SETTINGS_POPUP`；其他品牌或系统升级后广播名可能变化。
- 只拦截输入源键（厂商键值 `317` / `KEYCODE_GRAVE`），不影响遥控器其他按键。
- 桌面按键保护开启时，小米桌面下输入源键保持系统原生行为（打开输入源面板），不会弹出画质设置。
- 若同时启用其他会过滤按键的无障碍服务，可能产生冲突。
- 关闭无障碍服务或卸载应用后，输入源键恢复系统原生行为。

## License

[MIT](LICENSE)
