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

1. 在电视应用列表里打开 **TV 画质快捷键**，点击「打开无障碍设置」。
2. 在 设置 → 无障碍 中找到 **TV 画质快捷键** 并启用。

也可以用 adb 直接启用（注意：若电视上已有其他无障碍服务，`enabled_accessibility_services` 是冒号分隔的列表，需要追加而不是覆盖）：

```bash
adb shell settings put secure enabled_accessibility_services \
  com.dazmeg.tvpicturekey/com.dazmeg.tvpicturekey.PictureAccessibilityService
adb shell settings put secure accessibility_enabled 1
```

应用主界面会显示服务是否已开启，并提供「测试：打开画质设置 / 关闭画质弹窗」按钮，可在不按遥控器的情况下验证广播是否生效。

## 使用

启用无障碍服务后，直接按遥控器上的「输入源」键即可：

- HDMI 界面：弹出画质设置面板（不再出现输入源提示 toast）。
- 任意 App 内：同样弹出画质设置面板，不会触发 App 菜单。
- 返回键关闭弹窗。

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
    MainActivity.java                 # 状态 / 启用引导 / 测试按钮
    PictureAccessibilityService.java  # 过滤 KEYCODE_GRAVE 并发送画质广播
  res/xml/accessibility_service_config.xml
  res/values/strings.xml
  res/drawable/                       # 图标与 TV banner
scripts/build-apk.sh                  # 无 Gradle 构建脚本
```

## 已知限制

- 仅适用于小米电视系统：依赖 `com.xiaomi.mitv.settings` 的广播 `DISPLAY_SETTINGS_POPUP`；其他品牌或系统升级后广播名可能变化。
- 只拦截输入源键（厂商键值 `317` / `KEYCODE_GRAVE`），不影响遥控器其他按键。
- 若同时启用其他会过滤按键的无障碍服务，可能产生冲突。
- 关闭无障碍服务或卸载应用后，输入源键恢复系统原生行为。

## License

[MIT](LICENSE)
