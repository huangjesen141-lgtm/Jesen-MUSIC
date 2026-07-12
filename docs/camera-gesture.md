# 摄像头手势（竖屏联动封面点阵）

> 状态：**已完成响应增强**（可开关、真机识别与明显点阵联动）  
> 对应 Win：`cam:gesture`（手掌推粒子 / 捏合旋转 / 握拳收束）的 **手机形态**，非 3D 架 1:1 移植。  
> 更新日期：2026-07-12

---

## 1. 目标

在 **竖屏** 握机场景下，用 **前置摄像头** 捕捉手势，**实时联动封面点阵云**，而不是桌面端那套「坐姿 + 固定摄像头 + 3D 歌单架镜头」。

| 手势 | 点阵反应 |
|------|----------|
| **手掌张开** | 手附近的点被**局部推开**（手离开后回弹） |
| **握拳** | 点向手心**局部收束** |
| **捏合（拇指-食指）** | 点阵**缓慢旋转** |

---

## 2. 用户入口

1. 打开 App → **视觉控制台**（顶栏调色盘 / dock 调色盘）  
2. 打开开关：**摄像头手势**  
3. 首次会弹出 **相机权限**；允许后启动前置分析  
4. 主舞台顶部出现 HUD：`摄像头手势` + 当前状态文案  
5. 竖屏将手伸入前置镜头视野

关闭方式：视觉控制台再次关掉「摄像头手势」，或重置视觉设置。

---

## 3. 架构与数据流

```
前置 CameraX (ImageAnalysis, ~320×480, 隔帧)
        │
        ▼
MediaPipe Hand Landmarker (LIVE_STREAM, 优先 GPU / 回退 CPU)
        │
        ▼
HandGestureEngine.snapshot()  ──平滑──► HandGestureSnapshot
        │                                    │
        │                                    ├─ UI HUD（ViewModel ~120ms 轮询）
        │                                    │
        └────────────────────────────────────┴─ StageRenderView 每帧 sampleHand()
                                                    │
                                                    ▼
                                            封面点阵局部推开/收束/旋转
```

- **不跑全屏相机预览**（无预览窗，降低干扰与带宽）  
- 点阵绘制仍在 `StageRenderView`（Choreographer），手势采样与节拍采样同帧，不经过 10Hz 的 `uiState` 驱动整树重组  

---

## 4. 关键文件

| 路径 | 作用 |
|------|------|
| `app/src/main/java/com/mineradio/android/gesture/HandGestureSnapshot.kt` | 手势快照数据（坐标、开合、捏合、文案） |
| `app/src/main/java/com/mineradio/android/gesture/HandGestureEngine.kt` | CameraX + MediaPipe 引擎；启停、分析、平滑 |
| `app/src/main/java/com/mineradio/android/ui/StageRenderView.kt` | 点阵绘制；`sampleHand()` + 局部场位移 |
| `app/src/main/java/com/mineradio/android/data/VisualFxModels.kt` | `VisualFxSettings.cameraGesture` |
| `app/src/main/java/com/mineradio/android/data/VisualFxStore.kt` | 持久化键 `camGesture` |
| `app/src/main/java/com/mineradio/android/ui/VisualConsolePanel.kt` | 开关「摄像头手势」+ 说明文案 |
| `app/src/main/java/com/mineradio/android/player/MineradioViewModel.kt` | `setCameraGestureEnabled` / HUD 状态 |
| `app/src/main/java/com/mineradio/android/MainActivity.kt` | 权限申请、`LocalLifecycleOwner` 绑定、顶部 HUD |
| `app/src/main/AndroidManifest.xml` | `CAMERA`；`camera` / `camera.front` optional |
| `app/src/main/assets/hand_landmarker.task` | MediaPipe 手部模型（~7.8MB，float16） |
| `app/build.gradle.kts` | CameraX 1.4.1 + `com.google.mediapipe:tasks-vision:0.10.14` |

---

## 5. 手势识别细节（当前实现）

### 5.1 输入

- 镜头：`CameraSelector.DEFAULT_FRONT_CAMERA`  
- 分析：`ImageAnalysis` + `OUTPUT_IMAGE_FORMAT_RGBA_8888`  
- 目标分辨率：约 `320×480`（竖屏友好、省算力）  
- 节流：约 **隔帧** 分析（约 12–15 fps 量级，视设备刷新而定）  

### 5.2 坐标

- MediaPipe 归一化坐标：x 向右、y 向下  
- **镜像 X**（`1 - x`）：手往左 → 舞台往左，符合竖屏自拍习惯  
- 手掌中心 ≈ 腕 + 四个 MCP 平均  
- 映射到点阵归一化平面时，Y 略做偏移（`handY - 0.42`）以匹配「手在镜头中上部」的常见姿势  

### 5.3 开合 / 捏合

- **open**：四指 PIP 关节伸直度为主、指尖相对手腕触达距离为辅；弯指时不再容易误落到“无动作”中间区  
- **pinch**：拇指尖–食指尖距离按掌长与掌宽共同归一化，近则 pinch→1  
- 识别值采用快响应平滑，渲染帧间继续插值；短促张掌/握拳不会再被双重慢平滑吞掉  
- 连续 3 个分析结果未发现手后即退出跟踪，并让点阵自然回弹

### 5.4 点阵耦合（避免封面中心永久黑洞）

| 模式 | 条件（约） | 效果 |
|------|------------|------|
| 推开 | `open > 约 0.54` | 点沿「点→手」反方向位移，峰值约封面边长 18%，宽核衰减并在掌心连续过渡 |
| 收束 | `open < 约 0.46` | 点按距掌心的比例局部压缩，峰值强度约 0.72，避免越过掌心 |
| 旋转 | `pinch > 约 0.56` 且跟踪中 | 按帧时长累计 `handRot`，不受 60/120Hz 刷新率影响 |

手离开后平滑衰减，**不在封面中心做常驻径向踢**（曾导致任意封面正中空洞）。

跟踪时在手投影位置画淡色指示圆，便于对准。

### 5.5 HUD 文案示例

- `将手移入镜头` / `寻找手势…`  
- `手掌 · 推开点阵`  
- `握拳 · 收束点阵`  
- `捏合 · 旋转点阵`  
- `手势跟踪中`  
- 失败：`无法打开前置摄像头` / `手势启动失败`  

---

## 6. 权限与生命周期

- 权限：`android.permission.CAMERA`（运行时申请）  
- 开启：`MainActivity` → `RequestPermission` → `ViewModel.setCameraGestureEnabled(true, lifecycleOwner)`  
- 引擎：`HandGestureEngine.start(app, lifecycleOwner)`，随 Activity Lifecycle 绑定 CameraX  
- 关闭 / 重置视觉 / `ViewModel.onCleared`：`HandGestureEngine.stop()`  
- 冷启动：若 prefs 中 `camGesture=true` 且已有权限，`LaunchedEffect` 会重新 `start`  

**注意：** 部分 OEM 上 `adb shell pm grant … CAMERA` 可能因策略失败，需用户在系统弹窗点允许。

---

## 7. 持久化

`SharedPreferences`：`visual_fx` / `settings_json`

```json
{
  "camGesture": true,
  "preset": "…",
  "quality": "…",
  …
}
```

默认 **`camGesture: false`**（隐私与耗电，需用户主动开）。

---

## 8. 真机验证记录（PKC110 / 2026-07-12）

| 项 | 结果 |
|----|------|
| 编译 / 安装 | 通过（含 MediaPipe native so） |
| 视觉控制台开关可见 | 通过（可滚动到底部看到「摄像头手势」） |
| 权限 | 需用户授权（adb grant 在该机被策略拒绝） |
| 相机链路 | 开启后有前置 HAL 会话日志 |
| prefs | 可见 `"camGesture":true` |
| HUD | 可见「寻找手势…」等状态 |

### 2026-07-12 响应增强回归（PKC110）

- Debug APK 覆盖安装成功，应用 PID 存活，前置 Camera ID 1 由 Mineradio 正常持有。
- 实机无需预览窗即可识别张掌，HUD 正确显示「手掌 · 推开点阵」。
- 点阵在掌心附近出现清晰、大范围的局部推开和高亮，松手仍按 presence 衰减自然回弹。
- 新增纯 Kotlin 手势数学单测：张掌/握拳分离与捏合强度；全量 `testDebugUnitTest`、`assembleDebug` 均通过。

细粒度手势→点阵手感仍依赖现场对准与光线，属后续调参项。

---

## 9. 已知限制 / 后续可做

| 类型 | 说明 |
|------|------|
| 无预览窗 | 用户可能不知道手是否在画面内 → 可加小预览或骨架叠层 |
| 对准姿势 | 竖屏握机时手易出画；可提示「手机略前倾 / 手抬高」 |
| 力度参数 | 已提升为手机屏幕上清晰可见的默认值；后续仍可加入“手势力度”滑条供个人微调 |
| 后台 | 进后台应停分析（当前随 Lifecycle unbind，需回归测） |
| 多手 | 现仅 `numHands=1` |
| 与性能档位 | 手势分析与点阵同机；低端机建议「流畅」档 + 手势 |
| Win 差异 | 无 3D 架镜头、无桌面 HUD 骨架画布；语义对齐 Win 文案即可 |

---

## 10. 本地构建注意

- 模型路径：`app/src/main/assets/hand_landmarker.task`  
- 若缺失，可从 Google 存储拉取：  
  `https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task`  
- 首次同步 Gradle 会拉 MediaPipe / CameraX，包体与 so 体积会明显增加  

---

## 11. 一句话进度

> **竖屏前置摄像头手势已完成响应增强：开合/捏合判定更稳，短手势响应更快，推开/收束范围与幅度显著提升，真机已确认张掌能明显改变点阵云。**
