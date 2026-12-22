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

Jesen'MUSIC 以歌词舞台为中心。选曲后，封面点阵随节拍变化，歌词按歌曲进度高亮。沉浸模式可收起播放控件。

数据层**直接请求网易云**（EAPI/WEAPI），没有「填后端地址」这一步；DeepSeek API Key 仅在你本机设置里配置，用于基于红心歌单的智能推荐。

更完整的产品说明见 [docs/INTRODUCTION.md](docs/INTRODUCTION.md)。

---

## 功能一览

### 发现与播放
- 无歌时首页提供私人电台、天气电台与「发现音乐」入口，点击电台后才开始选曲。
- 在「发现音乐」中搜索、查看每日推荐、推荐歌单、我的歌单、最近播放和 AI 推荐。选曲后自动回到歌词舞台。
- 音质偏好、播放模式（顺序 / 单曲 / 随机）
- 后台播放、MediaSession、桌面小组件

### 歌词舞台
- 优先 `yrc` 逐字歌词，回退 `lrc` 逐句
- OpenGL ES 2.0 在 384×384 的方形表面上绘制 72×72 封面点阵，使用 128×128 封面纹理和随曲配色。
- 单路实时 PCM16 分析沿用播放器的解码数据，按播放时钟同步，无需麦克风或二次解码。
- 在「设置 → 节拍律动」选择关闭、柔和或清晰，默认清晰。关闭后显示静态点阵，歌词仍跟随播放。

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

测试覆盖歌词解析、队列清空、音质、加密表单、按需加载、天气情绪、实时 PCM 分析、舞台调度和旧设置兼容。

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
| 明文 HTTP | 默认禁止 | 仅 `music.126.net` 及其子域允许明文，用于兼容网易云返回的 HTTP 音源 |
| 应用备份 | `allowBackup=false` | 敏感 SharedPreferences 排除备份 |

网易云登录及 EAPI / WEAPI、DeepSeek、Open-Meteo 和远程图片使用 HTTPS。网络安全例外按域名生效，无法按文件类型区分。使用 HTTP 音源时，网络中的第三方可能看到或篡改音频和请求地址。播放器不会为这些请求添加登录 Cookie 或 AI 密钥。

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
│   │   │   ├── ui/                      # GPU 点阵、歌词排版与高亮
│   │   │   ├── lyrics/                  # YRC / LRC 解析
│   │   │   └── system/                  # 桌面小组件
│   │   └── res/                         # 图标、字符串、备份与网络安全配置
│   └── src/test/                        # JVM 单元测试
├── docs/
│   └── INTRODUCTION.md                  # 项目介绍（完整版）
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
- **视觉**使用 `GpuStageView` 按需绘制，最高 30 fps。暂停、后台、队列遮挡或关闭律动时停止连续绘制和节拍分析。
- **存储**：Encrypted session（Keystore）· SharedPreferences 偏好

---

## 权限

| 权限 | 用途 |
|------|------|
| `INTERNET` | 搜索、播放、登录、AI、天气 |
| `FOREGROUND_SERVICE` / `MEDIA_PLAYBACK` | 后台播放 |
| `POST_NOTIFICATIONS` | 媒体通知（Android 13+） |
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
- AndroidX Media3 · Coil · OkHttp
