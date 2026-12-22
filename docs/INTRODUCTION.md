# Jesen'MUSIC 项目介绍

> 一款以**歌词舞台**为核心的 Android 原生音乐 App。  
> 显示名：**Jesen'MUSIC** · 包名：`com.mineradio.android` · 版本：0.1.0

---

## 1. 它是什么

**Jesen'MUSIC** 把「听歌」做成竖屏沉浸体验：

- 舞台中央显示歌词与随曲配色的封面点阵。
- **直接连接网易云**，搜索、扫码登录、歌单、红心、音源解析都在手机上完成。
- 可选 **DeepSeek**：用你的红心歌单生成一批「还没听过、但可能合口味」的新歌。

目标用户：喜欢视觉氛围、愿意自己配置 AI Key、主要听网易云曲库的 Android 用户。

---

## 2. 设计理念

| 原则 | 体现 |
|------|------|
| 舞台优先 | 选曲后回到歌词舞台，打开全屏二级页时卸载舞台 |
| 手机习惯 | 侧滑返回、浮层返回键、沉浸时轻触唤出控件 |
| 无后端依赖 | 不装 Node、不填局域网地址，联网即可 |
| 密钥归用户 | AI Key、登录 Cookie 只存本机，不进仓库、不进 APK |
| 按需加载 | 冷启动只校验一次账号，点击电台才选曲，AI 由用户主动触发 |

视觉主色与桌面图标一致：深空黑底 + 青色霓虹（`#00F5D4`）+ 淡金点缀。

---

## 3. 核心能力

### 3.1 首页与发现
- 空队列首页采用本地图标，提供私人电台（需登录）、天气电台（Open-Meteo，无需登录）与「发现音乐」入口。
- 发现页提供搜索、每日推荐、我的歌单、AI 推荐。推荐歌单横向滚动，最近播放与搜索结果纵向滚动，按可见范围加载封面。
- 播放时首页展示歌词舞台和播放控件，可从顶栏重新进入发现。

### 3.2 播放与队列
- Media3 ExoPlayer 播放网易云解析出的音频 URL
- 多音质阶梯（Hi-Res → 无损 → 极高 → 标准）
- 顺序 / 单曲循环 / 随机
- 播放队列编辑、下一首插入、加入队列
- 前台服务 + MediaSession（锁屏 / 蓝牙 / 通知栏）
- 桌面小组件简易控制

### 3.3 歌词舞台
- 解析优先级：`yrc`（逐字）→ `lrc`（逐句）→ 歌名兜底
- 长句横向跟唱滚动
- 在「设置 → 节拍律动」中可选关闭、柔和、清晰，默认清晰。关闭后保留静态点阵和歌词跟唱。
- 开启律动且舞台可见、正在播放时，单路实时分析器只读取音频输出端实际消费的 PCM16 字节。其他编码直接透传。无需麦克风和第二次解码。
- 每约 12.5 毫秒生成一组节拍、低频和全频能量数据，256 槽环形表占 5 KiB。舞台按播放器时间插值，歌词高亮独立跟随歌曲进度。
- OpenGL ES 2.0 在居中的 384×384 不透明表面上，用一个矩形绘制 72×72 点阵。封面缺失时使用随曲渐变，着色器编译或链接失败时显示暗色静态封面。
- 沉浸模式：播放中控件自动淡出

### 3.4 账号体系
- 网易云**二维码登录**
- 登录后：歌单同步、红心、每日推荐、私人 FM
- 登出清除本地会话

### 3.5 AI 推荐（可选）
- 读取红心样本 → DeepSeek 生成推荐列表
- 结果本地缓存，避免重复烧额度
- 支持播放全部 / 随机 / 单曲加入队列

---

## 4. 架构概览

```text
┌─────────────────────────────────────────────┐
│                 MainActivity                 │
│   Compose UI · 系统返回栈 · 权限申请          │
└───────────────────┬─────────────────────────┘
                    │
         MineradioViewModel (UiState)
                    │
     ┌──────────────┼──────────────┐
     ▼              ▼              ▼
 MineradioApi   PlaybackEngine   Secure stores
 (网易云)        (ExoPlayer)     (AI Key / Cookie)
     │              │
     │              ├── Beat / Lyric pipeline
     │              └── MediaSession Service
     ▼
 DeepSeekClient / WeatherRadioClient
```

| 模块 | 职责 |
|------|------|
| `data/MineradioApi` | 搜索、歌单、音源、歌词、扫码登录、红心 |
| `data/NeteaseSession` | Cookie 加密读写 |
| `data/SecureAiConfigStore` | DeepSeek Key 加密读写 |
| `data/DeepSeekClient` | Chat Completions 推荐 |
| `player/*` | 队列、音质、睡眠定时、按播放时钟采样的实时 PCM 节拍分析 |
| `ui/LyricsStage` + `GpuStageView` | Compose 歌词裁绘、GPU 封面点阵与帧调度 |
| `MineradioApplication` | 共享 Coil 加载器，内存缓存上限 14 MiB，磁盘缓存上限 64 MiB |
| `system/MineradioWidget` | 桌面控件 |

**导航模型**采用单 Activity 与页面状态。`handleBackPress()` 处理系统返回，可从歌单曲目逐层返回我的歌单、发现页，再回到首页或歌词舞台。

舞台最高每秒请求 30 帧。暂停后绘制一帧静止画面，切后台时释放 EGL 上下文。队列遮挡时停止连续绘制，进入完整二级页或没有曲目时卸载舞台。回到前台后按需重建着色器与纹理。

共享 Coil 加载器按 128×128 解码舞台封面。单张 RGBA8 纹理为 64 KiB，矩形顶点数据为 64 字节。按每像素 4 字节和三缓冲估算，方形表面的颜色缓冲约为 1.69 MiB。驱动、合成器和应用其他资源另计。通知和锁屏封面通过 Media3 按最长边 384 px 降采样。

---

## 5. 数据流与隐私

### 5.1 网易云
- 登录、EAPI 和 WEAPI 使用 `https://music.163.com` 与 `https://interface.music.163.com`。
- 音频按接口返回的地址播放。Android 网络安全配置默认禁止 HTTP，仅对 `music.126.net` 及其子域开放例外，用于兼容 HTTP 音源。例外作用于域名，不能限定文件类型。
- 来自接口、最近播放与 AI 推荐缓存的远程封面统一使用 HTTPS。应用异步加载最长边 384 像素的封面，将压缩后的图片数据交给媒体会话，供通知和锁屏使用。
- 协议：EAPI / WEAPI（开源生态常见实现；协议常量公开，**不是**用户密钥）
- 会话：`MUSIC_U` 等 Cookie，**Android Keystore AES-GCM** 加密落盘

### 5.2 DeepSeek
- 出站：`https://api.deepseek.com/chat/completions`
- Key：用户设置页输入 → Keystore 加密；请求头 `Authorization: Bearer …`
- 上传内容：红心歌名/歌手样本（用于口味建模），**不含**网易云 Cookie

### 5.3 天气
- Open-Meteo 地理编码与预报 HTTPS API
- 用于天气电台曲风/心情映射

### 5.4 不上报
- 无自建分析 SDK
- 无强制账号体系（除网易云本身）
- `allowBackup=false`，敏感 SharedPreferences 排除系统备份

---

## 6. 安全与隐私

### 推 GitHub 时
- 仓库**不应**包含：API Key、Cookie、`local.properties`、签名文件、APK、调试截图 dump  
- `.gitignore` 已覆盖常见泄漏路径  
- 源码扫描：无 `sk-…` / `MUSIC_U=…` 硬编码  

### 运行时
| 资产 | 保护 |
|------|------|
| DeepSeek Key | Android Keystore + AES-GCM |
| 登录 Cookie | Android Keystore + AES-GCM（旧明文会迁移） |
| 网络 | 登录、业务接口与图片使用 HTTPS。仅网易云媒体 CDN `music.126.net` 及其子域允许 HTTP |
| 备份 | 默认关闭；规则排除密钥与 session |

### 已知限制
- 明文音源地址与音频内容可能被旁路读取或篡改。播放器独立加载音源，不附加网易云登录 Cookie 或 DeepSeek 密钥。
- 客户端持有 AI Key：Root / 内存调试理论上可取；企业级应改用自建后端代理。  
- 逆向可分析网易云请求构造：与各类开源客户端相同，请合法合规使用。

---

## 7. 构建信息

| 项 | 值 |
|----|----|
| language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| minSdk / targetSdk | 26 / 35 |
| 播放 | Media3 1.5.x |
| 网络 | OkHttp |
| 图片 | Coil |

常用命令：

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 8. 路线图（建议）

- [ ] 补充 Gradle Wrapper，降低环境门槛  
- [ ] Release 签名与 ProGuard / R8 混淆  
- [ ] 更完整的无障碍（TalkBack）与横屏策略  
- [ ] AI 走后端代理（可选），避免客户端长期持有 Key  
- [ ] 文档截图与英文 README  

---

## 9. 免责声明

Jesen'MUSIC 为个人 / 学习向开源客户端，**非**网易云或 DeepSeek 官方产品。  
请遵守第三方服务条款与版权法规；作者不对滥用行为负责。  
使用 DeepSeek 等付费 API 产生的费用由配置者自行承担。

---

## 10. 一句话总结

> **Jesen'MUSIC = 网易云直连播放器 × 沉浸歌词舞台 × 可选 AI 口味推荐**，  
> 密钥与登录只留在你手机里，仓库里不带秘密上 GitHub。
