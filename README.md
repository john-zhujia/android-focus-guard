# Android FocusGuard · 纯爱万岁

[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](LICENSE)

> 一款基于 Android 无障碍服务（AccessibilityService）的「意图拦截 + 情绪互动」防沉迷专注守护 App。  
> An Android digital wellbeing & mindful-use app built with Kotlin that intercepts distracting apps with an interactive intent & timer dialog.

---

## 核心特性

- **前台应用意图拦截（`AppWatcherService`）**：通过无障碍服务监听 `TYPE_WINDOW_STATE_CHANGED`，在打开目标应用（默认：小红书、哔哩哔哩、小黑盒）前弹出全屏意图确认界面。
- **目的选择 + 动态情绪反馈（`IntentDialogActivity` + `TimeWheelPicker`）**：
  - 使用前需明确目的（**搜资料** / **放松**）并设定时长（快捷按钮 5~60 分钟，或自定义物理惯性滚轮选择器 `1~120 分钟`）。
  - 随所选时长变化，界面展示 6 档动态情绪进度条与 GIF 动画反馈，帮助减少无意识长刷。
- **低功耗精确倒计时（`CountdownService`）**：
  - 适配 Android 14+ `specialUse` 前台服务类型。
  - 通知栏采用系统原生 `Chronometer` 倒计时与单次 `Handler.postDelayed` 调度，不每秒唤醒 CPU；到期时仅当用户仍停留在目标 App 前台才自动返回桌面。
- **ColorOS / 国产系统后台保活（`KeeperService` + `BootReceiver`）**：
  - 常驻轻量化前台守护服务 + 开机自启清理过期会话，缓解 OPPO / ColorOS 等系统杀后台导致无障碍服务掉线的问题。
  - 主界面提供「无障碍权限」「悬浮窗权限」「OPPO/系统电池白名单」一键跳转引导及今日各应用累计使用时长统计。

---

## 技术栈与项目结构

- **语言与平台**：Kotlin、Android SDK 34（`minSdk 26` / Android 8.0+）、Java 17
- **UI 与组件**：Material Components、ConstraintLayout、ViewBinding、Glide（限制分辨率加载 GIF 避免 OOM）、自定义 `TimeWheelPicker`

```text
.
├── .github/workflows/build.yml                 # GitHub Actions 自动构建 Debug APK
├── FocusGuard/
│   ├── app/
│   │   ├── build.gradle
│   │   └── src/main/
│   │       ├── AndroidManifest.xml
│   │       ├── kotlin/com/focusguard/
│   │       │   ├── AppWatcherService.kt        # 无障碍前台监听与防抖拦截
│   │       │   ├── IntentDialogActivity.kt     # 全屏意图确认与情绪动画界面
│   │       │   ├── TimeWheelPicker.kt          # 自定义惯性滚动时间选择器
│   │       │   ├── CountdownService.kt         # 前台倒计时与到期拦截服务
│   │       │   ├── KeeperService.kt            # 常驻保活前台服务
│   │       │   ├── BootReceiver.kt             # 开机自启与会话清理
│   │       │   ├── FocusGuardApp.kt            # Application 入口
│   │       │   └── MainActivity.kt             # 权限引导与今日统计主页
│   │       └── res/                            # 布局、主题、无障碍配置与 GIF/图标资源
│   ├── build.gradle / settings.gradle
│   ├── gradlew / gradlew.bat
│   └── 一键构建APK.bat                          # Windows 一键安装依赖并构建脚本
├── .gitignore
├── LICENSE
└── README.md
```

---

## 获取与构建 APK

### 方式一：GitHub Actions 云端自动构建（推荐）
1. 进入仓库的 **Actions → Build APK**。
2. 选择最近一次成功的工作流运行记录（或点击 **Run workflow** 手动触发）。
3. 在 Artifacts 中下载 `FocusGuard-debug`，解压得到 `app-debug.apk` 安装到手机即可。

### 方式二：本地构建
- **Android Studio**：直接打开 `FocusGuard/` 目录，等待 Gradle Sync 后点击 Run / Build APK。
- **命令行（Linux / macOS）**：
  ```bash
  git clone https://github.com/john-zhujia/android-focus-guard.git
  cd android-focus-guard/FocusGuard
  chmod +x gradlew
  ./gradlew assembleDebug
  ```
- **Windows 一键脚本**：在 `FocusGuard/` 目录下运行 `一键构建APK.bat`（会自动检测并引导安装 JDK 17 与 Android SDK 命令行工具）。

---

## 自定义监控应用

默认监控列表位于 [AppWatcherService.kt](FocusGuard/app/src/main/kotlin/com/focusguard/AppWatcherService.kt) 的 `DEFAULT_PACKAGES`：

```kotlin
val DEFAULT_PACKAGES = mapOf(
    "com.xingin.xhs" to "小红书",
    "tv.danmaku.bili" to "哔哩哔哩",
    "com.max.xiaoheihe" to "小黑盒"
)
```

可根据需要增删包名后重新编译打包。

---

## 权限与隐私说明

- **完全离线运行**：应用无任何后台服务器通信、无统计埋点、无账号体系，所有配置与今日统计仅保存在设备本地 `SharedPreferences` 中。
- **无障碍服务用途**：`AccessibilityService` 仅用于读取当前前台窗口所属包名以判断是否触发意图提醒，不读取屏幕文字内容或输入数据。

---

## 免责声明与许可协议

- **素材声明**：应用内部分动漫 GIF 与图标素材仅用于个人学习与交流演示，相关素材版权归原权利人所有；如有侵权，请联系删除或替换。
- **许可协议**：本项目采用 [MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)（SPDX: `LicenseRef-MITNC-1.0`，源码可用协议）发布。
