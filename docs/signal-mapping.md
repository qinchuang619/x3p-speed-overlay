# 车速信号映射说明

数据源：`S56_202306161348.csv`（全车 VHAL 属性 / VirtualCar SDK 信号映射总表，1270 条有效记录）。
由 `tools/extract_signals.py` 自动提取，原始结果见 `tools/speed_signals.json`。

## 核心信号

| 信号名 | VHAL propertyID | VirtualCarId | 类型 | 用途 |
|---|---|---|---|---|
| `PERF_VEHICLE_SPEED` | `0x11600207` | `1025 (0x401)` | FLOAT | **主车速信号**，单位 m/s，显示需 ×3.6 |
| `PERF_VEHICLE_SPEED_VALID` | `0x11400208` | 1026 | INT32 | 车速有效性（1 有效 / 2 无效），无效时降级显示 `--` |
| `GEAR_SELECTION` | `0x11400400` | 597 | INT32 | 档位（倒挡时表盘变色提示） |
| `ICM_VEHSPEED_DISP_RESPONE` | `0x21600C6F` | 680 | FLOAT | 仪表显示车速响应值（可作交叉校验/备用源） |
| `AP_NAVI_SPEED_LIMIT_VALUE` | `0x214000A3` | 1551 | INT32 | 导航限速值（超速提示） |
| `AP_NAVI_SPEED_LIMIT_UNITS` | `0x214000A2` | 1552 | INT32 | 限速单位 |

## CSV 原始行溯源

以下行号为 `S56_202306161348.csv` 的**物理行**（表头为第 1 行）。CSV 采用「引号内含换行」格式，
一条逻辑记录会跨 2–N 行，用 `csv` 模块按 7 列解析才能正确切分。

| 信号 | propertyID | VirtualCarId | type | 物理行区间 |
|---|---|---|---|---|
| `PERF_VEHICLE_SPEED` | `0x11600207` | `1025` | 60 | **1753–1755** |
| `PERF_VEHICLE_SPEED_VALID` | `0x11400208` | `1026` | 40 | 1756–1759 |
| `GEAR_SELECTION` | `0x11400400` | `597` | 40 | 1761–1778 |
| `ICM_VEHSPEED_DISP_RESPONE` | `0x21600C6F` | `680` | 60 | 8176–8178 |
| `AP_NAVI_SPEED_LIMIT_VALUE` | `0x214000A3` | `1551` | 40 | 3452–3480 |
| `AP_NAVI_SPEED_LIMIT_UNITS` | `0x214000A2` | `1552` | 40 | 3507–3512 |

车速主信号的原始文本（第 1753–1755 行）逐字如下：

```csv
0x84,"PERF_VEHICLE_SPEED
0x11600207",0x0,60,"PERF_VEHICLE_SPEED
1025",/,/
```

按表头 `AVNID, propertyID, AREAID, PropertyValueType, VirtualCarId, Value Description, VirtualCarValue`
还原为一条记录：

| 字段 | 值 | 解读 |
|---|---|---|
| AVNID | `0x84` | 通道标识。全表只有 `0x84`(941 条) / `0x86`(327 条) / `0x87`(2 条)；`_SET`/`_REQ`/`_SWACTIVE` 类命令信号只出现在 `0x86`，故推断 `0x86`≈下发、`0x84`≈上报。车速信号**只有 `0x84` 一条** |
| propertyID | `PERF_VEHICLE_SPEED` / `0x11600207` | 名称 + 十六进制属性 ID |
| AREAID | `0x0` | 全局区域（非分区属性） |
| PropertyValueType | `60` | 见下方「类型码互证」，即 FLOAT |
| VirtualCarId | `PERF_VEHICLE_SPEED` / `1025` | 名称 + **十进制** VirtualCarId |
| Value Description / VirtualCarValue | `/` | 无数值枚举表（连续量） |

### 类型码互证（不靠猜）

CSV 的 `PropertyValueType` 是 10 进制书写的类型位，数值上等于
`(propertyID & 0x00FF0000) >> 16`。全表 1270 条记录逐类型验证如下：

| type 码 | propertyID 类型位 | Android VehiclePropertyType | 代表性信号 |
|---|---|---|---|
| 10 | `0x00100000` | STRING | `VENDOR_UPDATE_MCU_REQ` |
| 20 | `0x00200000` | BOOLEAN | `DOOR_LOCK` |
| 40 | `0x00400000` | INT32 | `HVAC_POWER_ON`、`GEAR_SELECTION` |
| 41 | `0x00410000` | INT32_VEC | `INVERTER_OUTPUT_STATUS_INFO` |
| **60** | `0x00600000` | **FLOAT** | **`PERF_VEHICLE_SPEED`**、`HVAC_IN_OUT_TEMP` |
| 61 | `0x00610000` | FLOAT_VEC | `MBADAS_PARKING_SLOT_POSITION` |

把 `0x11600207` 按 AAOS 位域拆开：

```
0x11600207  →  group 0x1 (VENDOR) | area 0x1 (GLOBAL) | type 0x60 (FLOAT) | propId 0x0207
```

即 **vendor 全局 FLOAT 属性**，与 CSV 的 `AREAID=0x0`、`type=60` 完全一致，
也正是 AOSP 标准 `VehiclePropertyIds.VEHICLE_SPEED`。

### 关于 `1025` 与 `0x401`

CSV 的 VirtualCarId 列**一律用十进制书写**，全表不含字面量 `0x401`（出现 0 次）。
`0x401 = 1025`，两种写法指向同一 ID；工程常量 `VIRTUAL_CAR_ID_SPEED` 使用 `0x401` 仅为与十六进制风格统一。
全表 `VirtualCarId == 1025` 的记录**有且仅有 1 条**，即上表的车速主信号——不存在第二个车速通道。
另需注意 `0x116` 号段下还有 `EV_BATTERY_LEVEL`（`0x11600309`，vcid 774，同为 FLOAT），按名称区分即可。

## 读取路径设计

```
SpeedRepository (聚合 + 单位换算 + 有效性判断)
 ├─ AaosSpeedSource        默认：CarPropertyManager.getFloatProperty(0x11600207)
 ├─ VirtualCarSpeedSource  预留：按 VirtualCarId=1025 (0x401) 读取（待 SDK 到位后填 3 行）
 └─ DemoSpeedSource        无车机环境：模拟加减速，用于 UI 验证
```

### 单位换算（重要）

AAOS `VEHICLE_SPEED`（0x11600207）的标准单位是 **米/秒（m/s）**。
车机表盘显示需转换为 **km/h**：`kmh = value * 3.6f`。
`ICM_VEHSPEED_DISP_RESPONE`（0x21600C6F）已是显示值，接入时注意勿重复换算。

### 权限提示

`VEHICLE_SPEED` 在 AAOS 上通常要求 `android.car.permission.CAR_DYNAMICS_STATE`
（signature|privileged）。普通三方 APK 需平台签名或预置为系统应用才能读取；
详见 `docs/ai-bootstrap.md` 的「常见失败」章节。
