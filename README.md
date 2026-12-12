# X3P 车机悬浮表盘（8 款可切换）

**仓库地址**：https://github.com/qinchuang619/x3p-speed-overlay

一款可在奇瑞车机（Android Automotive）上运行的悬浮表盘：可拖动半透明悬浮窗。
前 4 款移植自 `Pan-wh/esp32-car-dashboard`，新增 3 款自研时速表，另有照片表盘，
设置中可随时切换并自动记住选择。4 款时速表直接读取**实时 VHAL 车速**，
读取失败时明确显示 `NO VHAL`，不回退模拟数据。

![8 款表盘预览](docs/images/our-8-faces.png)

## 适配车型

| 车系 | 车型 | 说明 |
|---|---|---|
| 奇瑞 iCAR | **iCAR 03 / 03T** | Android Automotive 车机，VHAL `PERF_VEHICLE_SPEED` |
| 奇瑞风云 | **风云 X3 / X3P / X3L** | Android Automotive 车机，VHAL `PERF_VEHICLE_SPEED` |

> App 名称沿用工程代号 `X3P-SpeedOverlay`，实际适用于上表全部车型。
> 不同车型的 VHAL 权限策略可能不同；若显示 `NO VHAL`，按下方权限脚本诊断。

## 表盘样式预览

下面 6 张是参考仓库 `Pan-wh/esp32-car-dashboard` 的原版样式图（图库存档于 `docs/images/`）：

| 模拟时钟 | 数字时钟 | 驾驶员车速表 |
|:---:|:---:|:---:|
| ![模拟时钟](docs/images/01-animated.png) | ![数字时钟](docs/images/02-minimal.png) | ![驾驶员车速表](docs/images/03-speed.png) |

| 多彩时钟 | 导航卡片（本工程已移除） | 照片 |
|:---:|:---:|:---:|
| ![多彩时钟](docs/images/04-color.png) | ![导航卡片](docs/images/05-nav-map.png) | ![照片](docs/images/06-photo.png) |

三态表情与全款式合成图：

| 驾驶员三态 | 全部 6 款合成 |
|:---:|:---:|
| ![三态](docs/images/speed-3stages.png) | ![全部表盘](docs/images/all-faces-v2.png) |

> 注：本工程实际提供 8 款，其中导航卡片已按需求移除，另新增环形 / 赛道 / 光带 3 款时速表。

## 8 款表盘

| # | 表盘 | 视觉 | 数据来源 |
|---|---|---|---|
| 1 | 模拟时钟 `analog` | 黑底 60 刻度、12/3/6/9 橙色，白色时分针 + 橙色秒针 | 系统时间 |
| 2 | 数字时钟 `digital` | 中文日期 + 无前导零 132px 大字 + SYNCED | 系统时间 |
| 3 | 驾驶员车速表 `speed` | 白底圆形 0–200 刻度、橙色圆头指针、驾驶员三态、底部子仪表 | **VHAL 实时车速** |
| 4 | 多彩时钟 `color` | 紫/粉/紫/紫四位数字 + 双圆点冒号 | 系统时间 |
| 5 | 环形时速表 `ring` | 浅底 270° 进度弧、分段配色（<100 绿 / 100–159 橙 / ≥160 红）、中央大字 | **VHAL 实时车速** |
| 6 | 赛道时速表 `sport` | 黑底 0–200 刻度、160+ 红线区、橙色圆头指针 + 数字读数 | **VHAL 实时车速** |
| 7 | 光带时速表 `bar` | 黑底大字 + 20 段彩色光带（绿→橙→红）+ 0/100/200 刻度 | **VHAL 实时车速** |
| 8 | 照片 `photo` | 青→黄→红渐变靶心占位（可替换为自定义照片） | 本地图片 |

> 原第 5 款「导航卡片 `nav`」已按需求移除。切换后悬浮窗立即变化，
> 选择保存在 `SharedPreferences`，重启自动恢复。

## 快速开始

- **先看效果（无需 Android）**：浏览器打开 `preview/index.html`，点击顶部 8 个表盘按钮切换；
  拖动表盘可移动，「演示加速」可观察 4 款时速表随车速变化。
- **上车机跑通**：严格按 [`docs/ai-bootstrap.md`](docs/ai-bootstrap.md) 执行；
  控制面板「表盘样式」下拉框选择后表盘切换即时生效（无需重启）。

## APK 安装

- 产物：`releases/X3P-SpeedOverlay-v1.0-debug.apk`（APK Signature Scheme v2 已签名，含全部素材）
- 安装：`adb install -r releases/X3P-SpeedOverlay-v1.0-debug.apk`
- 首次启动需授予「显示在其他应用上层」权限，并在控制面板选择表盘、点「启动悬浮表盘」
- **关于实时车速**：`android.car.permission.CAR_DYNAMICS_STATE` 是 `signature|privileged` 权限，
  debug 签名无法获得。APK 可正常安装并显示 8 款表盘，但 4 款时速表会显示 `NO VHAL`；
  要读到奇瑞 X3P 真实车速，请用权限抓取脚本定位可行路径：

```bash
# 只读诊断（安全，先看车机上权限定义和谁持有它）
bash tools/grab_car_dynamics_permission.sh

# 导出车机平台证书/持有者证书 → 判断能否用同一签名重签 APK
bash tools/grab_car_dynamics_permission.sh --extract

# 尝试 adb pm grant；检查 adb root 是否可用
bash tools/grab_car_dynamics_permission.sh --all

# 有 root 时：装成 priv-app + 权限白名单（危险，会写 /system，需二次确认）
bash tools/grab_car_dynamics_permission.sh --privapp
```

抓到的证书/日志保存在 `tools/car_permission/`。若平台证书是 AOSP testkey，
可下载对应 testkey 重签 APK；若 root 可用则走 priv-app 白名单方案。

## 车速数据来源

来自全车 VHAL 属性 / VirtualCar SDK 信号映射总表 `S56_202306161348.csv`：

| 信号 | propertyID | VirtualCarId | 说明 |
|---|---|---|---|
| PERF_VEHICLE_SPEED | 0x11600207 | 1025 | 主车速，m/s，显示 ×3.6 |
| PERF_VEHICLE_SPEED_VALID | 0x11400208 | 1026 | 有效性 |
| GEAR_SELECTION | 0x11400400 | 597 | 档位 |

详见 [`docs/signal-mapping.md`](docs/signal-mapping.md)。

## 结构

```
tools/extract_signals.py                 从 CSV 提取信号
tools/make_driver_transparent.py         驾驶员素材白底透明化
tools/grab_car_dynamics_permission.sh    CAR_DYNAMICS_STATE 权限诊断/证书提取/priv-app 安装
tools/ref/                               参考仓库素材与合成校验图
app/src/main/res/drawable-nodpi/         表盘底图 + 三态驾驶员素材
app/src/main/java/.../data/              数据源适配层（AAOS / VirtualCar 预留 / Demo）
app/src/main/java/.../overlay/
    DialFace.kt                          8 款表盘枚举 + 持久化 key
    SpeedDialView.kt                     8 款表盘统一绘制（Canvas）
    OverlayService.kt                    悬浮窗服务 + 运行时切换
preview/index.html                       H5 交互预览（8 款可切换）
preview/assets/                          预览用素材
docs/ai-bootstrap.md                     执行手册（编译/安装/验收/排障）
```

### 驾驶员车速表移植规格（参考仓库定稿 V5）

| 项目 | 规格 |
|---|---|
| 量程 / 角度 | 0–200 km/h，135° 起扫 270° |
| 刻度 | 41 小刻度 + 7 大刻度（0/40/80/120/160/200），灰→橙→红渐变 |
| 指针 | 橙色 `#FF9500` 圆头，内端 r=168、尖端 r=214（不遮挡中央插画） |
| 中央 | 驾驶员三态插画：平静 / 皱眉 / 咬牙 |
| 三态阈值 | >80 皱眉，>100 咬牙（源码 2026-10-20 定稿，旧文档 90/120 已过期） |
| 子仪表 | 底部白色圆 86×86：速度数字 + km/h + 链路状态点/文案 |
| 底图 | 纯白 `#FFFFFF`，圆形裁剪 |

### 新增 3 款时速表规格

| 表盘 | 量程 / 角度 | 关键参数 |
|---|---|---|
| 环形 `ring` | 0–200 / 135° 起扫 270° | 半径 172，环宽 20，外圈 11 个刻度（0/20/…/200），进度弧按速度分段染色 |
| 赛道 `sport` | 0–200 / 135° 起扫 270° | 21 个刻度（每 20 一大格），160–200 红色弧段，指针 r=26→158，中央数字读数 |
| 光带 `bar` | 0–200 | 20 段光带（每段 10 km/h），绿 0–99 / 橙 100–159 / 红 160–200，向上取整点亮当前段 |

三款均为圆形显示，共用状态点（LIVE/NO FIX/STALE/DEMO/BT OFF）与速度分段配色。

## 已知限制

- VirtualCar SDK 未提供 AAR/文档，`VirtualCarSpeedSource` 为占位；默认走 AAOS 标准 VHAL。
- 读取真实车速需要平台签名（`CAR_DYNAMICS_STATE`）；无权限时 4 款时速表显示 `NO VHAL`，
  不会用 Demo 模拟数据冒充实时车速（`DemoSpeedSource` 仅保留作调试备用）。
- 照片表盘在 Android 端保留靶心占位（预留 `setPhotoBitmap()` 接口）；H5 预览支持上传图片。
- 本机已搭建编译工具链（`.toolchain/`），APK 可直接用工程内命令重新编译，详见执行手册。
