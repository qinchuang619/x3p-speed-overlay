# 交给 AI 执行：X3P 车机悬浮车速表从零跑通

> **这份文档是写给 AI（或第一次接触本项目的人）的执行手册。**
> 目标：让一个没有任何上下文的 AI，只凭本仓库 + 这份文档，就能完成
> **准备 android.car → 编译 APK → 安装到 X3P 车机 → 授权悬浮窗 → 逐项验收**。
> 文中命令均可直接复制运行；每步给出**预期输出**，用于判断成败。

> 本项目是 **Android（AAOS）应用**，不是 ESP32 固件。
> 车速数据源来自 VHAL `0x11600207`（见 `docs/signal-mapping.md`），
> UI 前 4 款移植自 `Pan-wh/esp32-car-dashboard`（模拟时钟 / 数字时钟 /
> 驾驶员车速表 / 多彩时钟），另新增 3 款自研时速表（环形 / 赛道 / 光带）与照片表盘，
> 共 8 款，可在设置中切换；原导航卡片已移除。

---

## ★ 最小验证路径（15 分钟，看到悬浮表盘就算成功）

**只想先确认 UI 与悬浮窗机制能跑、不依赖真实车速？走这条路。**
不需要车机、不需要平台签名、不需要 android.car。

```bash
# 本机浏览器直接打开交互预览（无需 Android 环境）
# 打开 preview/index.html —— 可拖动表盘 + 顶部 8 款表盘按钮 + 演示加速 + 三态表情
```
**成功标志**：浏览器中出现车机模拟界面，左上角圆形表盘可拖动；
点击顶部「模拟时钟 / 数字时钟 / 驾驶员车速表 / 多彩时钟 / 环形 / 赛道 / 光带 / 照片」
8 个按钮能分别切换；切回驾驶员车速表后点「演示加速」，车速变化，>80 皱眉、>100 咬牙；
切到环形/赛道/光带时进度弧、指针、光带随车速变化，≥160 转红。

> 这一步验证了 UI 逻辑与交互设计。**没验证**：APK 编译、悬浮窗权限、真实 VHAL 读数。
> 要真正上车机，继续往下。

---

## 0. 先决条件（AI 请先逐项检查，缺什么先装什么）

| 依赖 | 检查命令 | 要求 |
|------|---------|------|
| JDK 17 | `java -version` | 17（AGP 8.5 / Kotlin 1.9 要求） |
| Android Studio | `studio --version` 或 GUI | Hedgehog (2023.1) 或更新 |
| Android SDK | `echo $ANDROID_HOME` | API 34 已安装 |
| Gradle | 用工程自带 wrapper `./gradlew` | 无需单独安装 |
| adb | `adb version` | 任意 |
| X3P 车机 | USB 调试已开 | 见下 |

**android.car.jar（关键，编译必需）**：
`compileOnly(files("libs/android.car.jar"))` 依赖此文件，三种来源任选其一：

1. **AAOS 模拟器 / 车机系统镜像**：从系统镜像提取 `android.car.jar`
   ```bash
   adb pull /system/framework/android.car.jar ./app/libs/android.car.jar
   ```
2. **Android SDK Platform**：部分 AAOS SDK 在 `platforms/android-34/extensions/` 提供
3. **车机厂商 SDK**：向 X3P 厂商索取包含 `android.car` 的 platform SDK

> 没有 android.car.jar 时，可临时把 `app/build.gradle.kts` 中的
> `compileOnly(files("libs/android.car.jar"))` 注释掉，
> 并临时注释 `AaosSpeedSource.kt`，改用 DemoSpeedSource 编译验证 UI。

---

## 1. 检查信号映射（确认车速信号来自 CSV 总表）

```bash
python tools/extract_signals.py "C:/Users/chuang619/Desktop/车速表/S56_202306161348.csv" tools/speed_signals.json
```

**预期输出**（6 行）：
```
parsed 1270 rows, selected 6 signals -> tools/speed_signals.json
  PERF_VEHICLE_SPEED               prop=0x11600207 vcid=1025   type=60
  PERF_VEHICLE_SPEED_VALID         prop=0x11400208 vcid=1026   type=40
  GEAR_SELECTION                   prop=0x11400400 vcid=597    type=40
  ICM_VEHSPEED_DISP_RESPONE        prop=0x21600C6F vcid=680    type=60
  AP_NAVI_SPEED_LIMIT_VALUE        prop=0x214000A3 vcid=1551   type=40
  AP_NAVI_SPEED_LIMIT_UNITS        prop=0x214000A2 vcid=1552   type=40
```

---

## 2. 编译 APK

```bash
cd x3p-speed-overlay
./gradlew assembleDebug
```

**预期输出**：
```
BUILD SUCCESSFUL in 30s
```
产物：`app/build/outputs/apk/debug/app-debug.apk`

> 若报 `android.car` 找不到 → 回到第 0 节补 android.car.jar。
> 若报 SDK 版本问题 → 确认 SDK Manager 装了 API 34。

---

## 3. 安装到 X3P 车机

```bash
# 确认车机已连接
adb devices
# 预期：列出一台设备，状态 device

# 安装
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

**预期输出**：`Success`

> 车机若禁止adb安装第三方应用，需在开发者选项中开启「允许通过USB安装」，
> 或用 `adb root && adb remount` 后推送到 `/system/priv-app/`（需平台签名场景）。

---

## 4. 授权悬浮窗 + 启动

在车机上打开「悬浮表盘」App：

1. 点「授予悬浮窗权限」→ 在系统设置中允许本应用的「显示在其他应用上层」
2. 在「表盘样式」下拉框选择款式（默认驾驶员车速表）
3. 点「启动悬浮表盘」→ 左上角出现所选表盘
4. 悬浮窗运行时再次改下拉框 → 表盘立即切换（无需重启）
5. 拖动表盘可移动到任意位置；点表盘右上角 × 关闭

**验证数据源**：
- 若调试 Toast 显示 `VHAL 读取错误` 或 `无法获取 CarPropertyManager`，
  说明当前应用没有读取车速权限 → 见第 6 节失败对照表（会自动回退到 Demo 数据源）。

---

## 5. 验收清单（AI 请逐条确认后再宣告完成）

| # | 检查项 | 怎么验 | 通过标准 |
|---|--------|--------|---------|
| 1 | 信号映射正确 | 跑第 1 节脚本 | 输出 6 个信号，车速 = 0x11600207 |
| 2 | APK 编译 | `./gradlew assembleDebug` | `BUILD SUCCESSFUL` |
| 3 | 安装到车机 | `adb install -r` | `Success` |
| 4 | 悬浮窗权限 | 车机设置中授权 | App 状态显示「已授予」 |
| 5 | 表盘显示 | 点启动 | 出现圆形半透明表盘 |
| 6 | 可拖动 | 按住表盘拖动 | 表盘跟随移动 |
| 7 | 真实车速 | 车机行驶或注入 VHAL | 数字随车速变化（m/s×3.6） |
| 8 | 三态表情 | 车速 >80 / >100 | 皱眉 / 咬牙 |
| 9 | 8 款切换 | 下拉框依次选 8 款 | 悬浮窗即时显示对应表盘（导航已移除） |
| 10 | 选择持久化 | 选款后杀进程重启 App | 自动恢复上次选择 |
| 11 | 关闭 | 点 × | 表盘消失 |

---

## 6. 常见失败

| 现象 | 原因 | 解法 |
|------|------|------|
| 编译报 `android.car` 找不到 | 缺 android.car.jar | 按第 0 节 pull 或换 platform SDK |
| 编译报 Kotlin/AGP 版本 | JDK 不是 17 | 装 JDK 17 并在 Android Studio 中指定 |
| `adb devices` 无设备 | USB 调试未开 / 线材问题 | 开启车机开发者选项 + USB 调试 |
| 表盘显示 `NO VHAL` | 无平台签名权限或系统无 android.car 服务 | 确认 X3P 为 AAOS 且应用平台签名；只读真实车速，不回退 Demo |
| `adb install` 被拒 | 车机禁止第三方安装 | 开启「允许USB安装」或预置到 system/priv-app |
| 表盘不出现 | 悬浮窗权限未授予 | 设置中允许「显示在其他应用上层」 |
| Toast `无法获取 CarPropertyManager` | 非 AAOS 或无 android.car 权限 | 应用需平台签名；先用 Demo 源验证 UI |
| Toast `VHAL 读取错误` | 属性不可读 / 无权限 | 声明 `CAR_DYNAMICS_STATE` 并签名；检查属性是否启用 |
| 车速显示为 0 但无报错 | 速度值单位/属性错误 | 确认用 0x11600207（m/s），乘 3.6；勿用显示值属性 |
| 车速显示为 3.6 倍 | 用了已是 km/h 的显示值属性 | 改用 0x11600207 或去掉 ×3.6 |

---

## 7. VirtualCar SDK 接入（SDK 到位后）

当前只有信号映射表，没有 SDK 包/文档，因此 `VirtualCarSpeedSource` 是占位实现。
SDK 到位后：

1. 把 SDK 的 AAR/JAR 放入 `app/libs/`，在 `build.gradle.kts` 增加 `implementation(files("libs/xxx.aar"))`
2. 打开 `data/VirtualCarSpeedSource.kt`，在 `readSpeedKmh()` 中填入真实调用：
   ```kotlin
   val vc = VirtualCar.getInstance(context)
   val mps = vc.getFloatProperty(SignalIds.VIRTUAL_CAR_ID_SPEED)  // 1025, m/s
   return mps * SignalIds.MS_TO_KMH
   ```
3. 在 `overlay/OverlayService.kt` 的 `startSource()` 中把默认源改为 `VirtualCarSpeedSource`
4. 重跑第 2、3 节，按第 5 节验收

**改完必须**：
```bash
./gradlew assembleDebug   # 编译通过
```

---

## 8. 设计约定（改代码时）

- `data/` 是数据源层，返回统一 km/h；新增数据源实现 `SpeedSource` 接口即可
- `overlay/DialFace.kt` 定义 8 款表盘枚举，**顺序必须与 `arrays.xml` 的 `face_labels` 一致**
  （analog, digital, speed, color, ring, sport, bar, photo；nav 已移除），`PREF_KEY` 为持久化 key
- `overlay/SpeedDialView.kt` 统一绘制 8 款表盘：其中 speed 忠实移植参考仓库 V5 定稿——
  底图/三态素材来自 `res/drawable-nodpi/`，指针内端 r=168、尖端 r=214，
  三态阈值 **>80 皱眉 / >100 咬牙**（源码 2026-10-20 定稿；旧文档 90/120 已过期）
- 切换链路：`MainActivity` 下拉框 → `SharedPreferences` → `OverlayService.onStartCommand(EXTRA_FACE)`
  → `dialView.setFace()`；服务冷启动从偏好恢复，改 UI 时两处仍需同步
- 素材白底透明化脚本：`tools/make_driver_transparent.py`（等价参考仓库 `ui_img_make_bg_transparent`）
- 新增 3 款时速表（ring/sport/bar）均读真实 VHAL 车速，共用 135° 起扫 270°、
  0–200 量程与 `<100 绿 / 100–159 橙 / ≥160 红` 分段配色；光带为 20 段、向上取整点亮
- `preview/index.html` 是 H5 等价实现（同一套素材、8 款按钮），改 UI 逻辑时两处保持同步
- 信号常量集中在 `data/SignalIds.kt`，来源 `docs/signal-mapping.md`
- 注意：表盘量程 **200 km/h**，AAOS 车速需 ×3.6 后若 >200 会被截断显示
- `tools/grab_car_dynamics_permission.sh`：诊断/提取 `CAR_DYNAMICS_STATE`；默认只读，
  `--extract` 导出证书，`--privapp` 才写 `/system`（需 root + 二次确认）

---

## 9. 已编译 APK（本机产出，可直接安装）

- 路径：`releases/X3P-SpeedOverlay-v1.0-debug.apk`（12 MB，APK Signature Scheme v2）
- 安装：`adb install -r releases/X3P-SpeedOverlay-v1.0-debug.apk`
- 本机编译环境：JDK 17 + Android SDK 34 + AGP 8.5.2 + Gradle 8.7；
  `app/libs/android.car.jar` 是编译期桩，运行时由真机 AAOS 提供真实 `android.car` 类
- **实时车速签名限制**：debug 签名无法取得 `CAR_DYNAMICS_STATE`（`signature|privileged`）。
  安装后 8 款表盘均可正常使用，但 4 款时速表车速显示 `NO VHAL`；按下面顺序排查：
  ① `bash tools/grab_car_dynamics_permission.sh --all` 诊断权限与 root；
  ② 若抓到 AOSP testkey 平台证书 → 用对应 testkey 重签；
  ③ 若 `adb root` 可用 → `bash tools/grab_car_dynamics_permission.sh --privapp` 装成 priv-app + 白名单。
