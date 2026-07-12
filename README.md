# Jesen'MUSIC

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="Jesen'MUSIC icon" />
</p>

**Jesen'MUSIC** 是一款 Android 原生音乐客户端：深色歌词舞台、网易云直连、扫码登录、歌单与 AI 推荐，安装即可用，不依赖电脑端后端。

| 项 | 值 |
|----|----|
| 显示名 | **Jesen'MUSIC** |
| 包名 | `com.mineradio.android` |
| 平台 | Android 8.0+（minSdk 26） |
| 技术 | Kotlin · Jetpack Compose · Media3/ExoPlayer |
| 版本 | 0.1.0 |

---

## 项目介绍

Jesen'MUSIC 面向「边听边沉浸」的场景：播放时以**歌词舞台**为中心，封面粒子、节拍光效、沉浸模式与系统返回层级都按手机使用习惯打磨。

数据层**直接请求网易云**（EAPI/WEAPI），没有「填后端地址」这一步；DeepSeek API Key 仅在你本机设置里配置，用于基于红心歌单的智能推荐。

更完整的产品说明见：[docs/INTRODUCTION.md](docs/INTRODUCTION.md)  
摄像头手势说明见：[docs/camera-gesture.md](docs/camera-gesture.md)

---

## 功能一览

### 发现与播放
- 每日推荐、私人电台、天气电台
- 推荐歌单 / 我的歌单、搜索、播放队列
- 音质偏好、播放模式（顺序 / 单曲 / 随机）
- 后台播放、MediaSession、桌面小组件

### 歌词舞台
- 优先 `yrc` 逐字歌词，回退 `lrc` 逐句
- 封面主视觉 + 粒子场 + 节拍/能量驱动光效（解码 PCM，无需麦克风）
- 视觉预设与 DIY 控制台（粒子、光晕、电影感、边缘等）
- 可选前置摄像头手势联动点阵（需授权）

### 账号与个性化
- 网易云**扫码登录**（Cookie 本地加密存储）
- 红心、收藏到歌单、听歌历史
- **DeepSeek 推荐**：读取红心样本生成新歌推荐（可选，需自备 API Key）

### 体验细节
- 二级页 / 浮层统一支持系统侧滑与「返回」
- 沉浸模式：播放时自动淡出控件
- 睡眠定时、缓存清理

---

## 截图与界面

本地调试产生的 UI dump / 截图**不会**进入仓库（见 `.gitignore`）。运行后可自行截图补充到 `docs/screenshots/`。

---

## 环境要求

- Android Studio Ladybug+ 或命令行 Gradle
- JDK 17
- Android SDK 35
- 真机或模拟器 **API 26+**

本仓库未附带 Gradle Wrapper 时，可使用本机已安装的 Gradle，或在 Android Studio 中同步工程自动生成 Wrapper。

---

## 构建与运行

### Android Studio

1. 打开本仓库根目录  
2. 同步 Gradle  
3. 选择设备 → Run `app`

### 命令行

```bash
# 若已配置 gradle wrapper
./gradlew :app:assembleDebug

# 或本机 gradle
gradle :app:assembleDebug

adb install -r app/build/outputs/apk/debug/app-debug.apk
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

### 单元测试

```bash
gradle :app:testDebugUnitTest
```

覆盖歌词解析、队列、音质、加密表单、天气情绪、手势数学等。

---

## 配置说明

### 网易云登录
1. 打开 App → 登录 / 设置  
2. 扫码登录网易云  
3. 登录态（`MUSIC_U` 等）仅保存在本机，**AES-GCM + Android Keystore 加密**

无需配置服务器地址。

### DeepSeek（可选）
1. 设置 → DeepSeek AI  
2. 填入你自己的 API Key（形如 `sk-…`）  
3. 保存后用于「AI 推荐」页  

密钥同样经 **Android Keystore** 加密存储，**不会**写进 APK 或本仓库。

> **请勿**把 API Key、Cookie、`local.properties`、签名密钥提交到 Git。

---

## 安全说明（推送 / 开源前必读）

| 内容 | 仓库中 | 设备上 |
|------|--------|--------|
| DeepSeek API Key | 无硬编码 | Keystore 加密 |
| 网易云 Cookie | 无硬编码 | Keystore 加密 |
| 明文 HTTP | 已禁止 | 仅 HTTPS 出站 |
| 应用备份 | `allowBackup=false` | 敏感 SharedPreferences 排除备份 |

仓库已忽略：

- `local.properties`、`*.apk`、`*.jks` / `*.keystore`
- 根目录 adb 截图 / UI dump、`emulator-debug/`
- 本地笔记与临时脚本

推送前建议：

```bash
git status
# 确认没有 local.properties / apk / 截图 dump
```

若 API Key 曾泄露，请到 DeepSeek 控制台轮换。

更细的安全与架构说明见 [docs/INTRODUCTION.md](docs/INTRODUCTION.md#安全与隐私)。

---

## 项目结构

```text
android-native/
├── app/
│   ├── src/main/
│   │   ├── java/com/mineradio/android/
│   │   │   ├── MainActivity.kt          # UI / 导航 / 系统返回
│   │   │   ├── data/                    # 网易云 API、登录、AI、天气
│   │   │   ├── player/                  # ExoPlayer、队列、节拍
│   │   │   ├── ui/                      # 歌词舞台、视觉控制台
│   │   │   ├── gesture/                 # 摄像头手势
│   │   │   ├── lyrics/                  # YRC / LRC 解析
│   │   │   └── system/                  # 桌面小组件
│   │   ├── res/                         # 图标、字符串、备份与网络安全配置
│   │   └── assets/hand_landmarker.task  # MediaPipe 手势模型
│   └── src/test/                        # JVM 单元测试
├── docs/
│   ├── INTRODUCTION.md                  # 项目介绍（完整版）
│   └── camera-gesture.md                # 手势功能说明
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

---

## 技术栈

- **UI**：Jetpack Compose · Material 3  
- **播放**：Media3 ExoPlayer · MediaSession 前台服务  
- **网络**：OkHttp · 网易云 EAPI/WEAPI  
- **AI**：DeepSeek Chat Completions（可选）  
- **视觉**：自定义 `StageRenderView` 粒子舞台 · CameraX + MediaPipe Hands  
- **存储**：Encrypted session（Keystore）· SharedPreferences 偏好

---

## 权限

| 权限 | 用途 |
|------|------|
| `INTERNET` | 搜索、播放、登录、AI、天气 |
| `FOREGROUND_SERVICE` / `MEDIA_PLAYBACK` | 后台播放 |
| `POST_NOTIFICATIONS` | 媒体通知（Android 13+） |
| `CAMERA` | 仅在开启「摄像头手势」时申请 |
| `WAKE_LOCK` | 播放保活 |

---

## 免责声明

- 本项目为学习 / 个人兴趣向客户端，与网易云音乐、DeepSeek **无官方关联**。  
- 请遵守网易云与 DeepSeek 服务条款及当地法律法规。  
- 请勿将本项目用于商业爬取或未授权分发版权内容。  
- 使用第三方 API Key 产生的费用由配置者自行承担。

---

## License

尚未指定开源许可证。若公开仓库，请自行补充 `LICENSE`（例如 MIT / Apache-2.0）。

---

## 致谢

- 网易云音乐 Web / 移动端协议生态中的公开研究与开源实现  
- [DeepSeek](https://www.deepseek.com/)  
- [MediaPipe](https://ai.google.dev/edge/mediapipe) · AndroidX Media3 · Coil · OkHttp
