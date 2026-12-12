#!/usr/bin/env bash
# =============================================================================
# grab_car_dynamics_permission.sh
# 从奇瑞 X3P 车机诊断 / 提取 / 获取 android.car.permission.CAR_DYNAMICS_STATE
#
# 背景：CAR_DYNAMICS_STATE 的保护级别是 signature|privileged，普通 debug 签名
#       拿不到。本脚本提供三条可行的获取路径：
#         A. 提取车机平台证书/持有者证书 → 用相同签名重签 APK
#         B. adb pm grant（多数车机无效，但试一下成本很低）
#         C. adb root 后把 APK 装成 priv-app + 权限白名单（不依赖平台签名）
#
# 用法：
#   bash tools/grab_car_dynamics_permission.sh                 # 只读诊断（默认，安全）
#   bash tools/grab_car_dynamics_permission.sh --all           # 诊断 + 导出证书 + grant 尝试
#   bash tools/grab_car_dynamics_permission.sh --extract       # 导出持有者/平台证书到本地
#   bash tools/grab_car_dynamics_permission.sh --grant         # 尝试 adb pm grant
#   bash tools/grab_car_dynamics_permission.sh --check-root    # 检查 adb root 是否可用
#   bash tools/grab_car_dynamics_permission.sh --privapp       # 装成 priv-app（危险！需 root + 二次确认）
#   bash tools/grab_car_dynamics_permission.sh --privapp --apk /path/to/app.apk
#
# 注意：默认模式完全只读，不会修改车机任何内容。只有 --privapp 会写 /system。
# =============================================================================

set -u

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
WORKSPACE="$(cd "$PROJECT_ROOT/.." && pwd)"
TOOLCHAIN="$WORKSPACE/.toolchain"
OUT_DIR="$SCRIPT_DIR/car_permission"
PKG="com.x3p.speedoverlay"
PERM="android.car.permission.CAR_DYNAMICS_STATE"
DEFAULT_APK="$PROJECT_ROOT/releases/X3P-SpeedOverlay-v1.0-debug.apk"

DO_DIAG=1; DO_EXTRACT=0; DO_GRANT=0; DO_ROOT=0; DO_PRIVAPP=0; APK="$DEFAULT_APK"
[ $# -eq 0 ] && set -- --diag

while [ $# -gt 0 ]; do
  case "$1" in
    --diag|--diagnose) DO_DIAG=1 ;;
    --extract|--certs) DO_EXTRACT=1; DO_DIAG=1 ;;
    --grant) DO_GRANT=1; DO_DIAG=1 ;;
    --check-root) DO_ROOT=1; DO_DIAG=1 ;;
    --privapp) DO_PRIVAPP=1; DO_ROOT=1; DO_DIAG=1 ;;
    --apk) shift; APK="${1:-$DEFAULT_APK}" ;;
    --all) DO_EXTRACT=1; DO_GRANT=1; DO_ROOT=1; DO_DIAG=1 ;;
    -h|--help) sed -n '2,24p' "$0"; exit 0 ;;
    *) echo "未知参数: $1（用 --help 查看用法）"; exit 2 ;;
  esac
  shift
done

# ---------- 输出样式 ----------
if [ -t 1 ]; then
  C_R="\033[31m"; C_G="\033[32m"; C_Y="\033[33m"; C_B="\033[36m"; C_0="\033[0m"
else
  C_R=""; C_G=""; C_Y=""; C_B=""; C_0=""
fi
sec(){ printf "\n${C_B}===== %s =====${C_0}\n" "$*"; }
ok(){ printf "  ${C_G}[OK]${C_0} %s\n" "$*"; }
warn(){ printf "  ${C_Y}[!!]${C_0} %s\n" "$*"; }
err(){ printf "  ${C_R}[XX]${C_0} %s\n" "$*"; }
info(){ printf "       %s\n" "$*"; }

# ---------- 工具定位 ----------
find_adb() {
  if command -v adb >/dev/null 2>&1; then command -v adb; return 0; fi
  local c
  for c in "$TOOLCHAIN/android-sdk/platform-tools/adb.exe" \
           "$TOOLCHAIN/android-sdk/platform-tools/adb"; do
    [ -x "$c" ] && { echo "$c"; return 0; }
  done
  return 1
}
find_keytool() {
  if command -v keytool >/dev/null 2>&1; then command -v keytool; return 0; fi
  local c
  for c in "$TOOLCHAIN"/jdk*/bin/keytool.exe "$TOOLCHAIN"/jdk*/bin/keytool; do
    [ -x "$c" ] && { echo "$c"; return 0; }
  done
  return 1
}

ADB="$(find_adb || true)"
KEYTOOL="$(find_keytool || true)"

sec "环境检查"
if [ -z "$ADB" ]; then
  err "找不到 adb。请把 Android platform-tools 加入 PATH，或确认工程同级 .toolchain/android-sdk/platform-tools 存在。"
  exit 1
fi
ok "adb: $ADB"
if [ -n "$KEYTOOL" ]; then ok "keytool: $KEYTOOL"; else warn "未找到 keytool，证书指纹步骤将跳过"; fi
mkdir -p "$OUT_DIR"

# ---------- 设备连接 ----------
sec "车机连接"
"$ADB" devices > "$OUT_DIR/adb_devices.txt" 2>&1
cat "$OUT_DIR/adb_devices.txt"
DEVICE_COUNT=$("$ADB" devices 2>/dev/null | grep -c -E '^\S+\s+device$')
if [ "$DEVICE_COUNT" -eq 0 ]; then
  err "没有已连接的车机。请："
  info "1) 车机开启 USB 调试（开发者选项）"
  info "2) USB 连接 PC，车机上点「允许 USB 调试」"
  info "3) 若用 adb over network：adb connect <车机IP>:5555"
  exit 1
fi
ok "检测到 $DEVICE_COUNT 台设备"

if [ "$DEVICE_COUNT" -gt 1 ]; then
  warn "多台设备，以下命令会作用于默认设备；如需指定请设置环境变量 ANDROID_SERIAL"
fi

# ---------- 诊断 ----------
if [ "$DO_DIAG" -eq 1 ]; then
  sec "设备信息"
  for prop in ro.product.brand ro.product.model ro.build.version.release \
              ro.build.version.sdk ro.build.type ro.build.fingerprint; do
    v="$("$ADB" shell getprop "$prop" 2>/dev/null | tr -d '\r')"
    info "$prop = ${v:-<空>}"
  done

  sec "权限定义与保护级别"
  "$ADB" shell "pm list permissions -f" 2>/dev/null | grep -i "$PERM" | tee "$OUT_DIR/permission_definition.txt"
  DEF=$("$ADB" shell "pm list permissions -f" 2>/dev/null | grep -ci "$PERM")
  if [ "$DEF" -eq 0 ]; then
    err "车机上未找到 $PERM —— 可能不是标准 AAOS 系统，请确认车型/固件"
  else
    ok "权限存在（protectionLevel 见上，通常为 signature|privileged）"
  fi

  sec "本应用当前状态"
  "$ADB" shell "dumpsys package $PKG" 2>/dev/null \
    | grep -i -E "CAR_DYNAMICS|grantedPermissions|versionName" \
    | head -20 | tee "$OUT_DIR/our_package_status.txt"
  if "$ADB" shell "dumpsys package $PKG" 2>/dev/null | grep -qi "$PERM.*granted=true"; then
    ok "本应用已持有 $PERM"
  else
    warn "本应用尚未持有 $PERM（车速表会显示 NO VHAL）"
  fi

  sec "谁持有这个权限（含系统应用）"
  "$ADB" shell dumpsys package 2>/dev/null \
    | awk '/^Package \[/ { p=$2; gsub(/[\[\]]/,"",p) } /CAR_DYNAMICS_STATE/ { printf "  %-42s %s\n", p, $0 }' \
    | head -60 | tee "$OUT_DIR/permission_holders.txt"
  HOLDERS=$(wc -l < "$OUT_DIR/permission_holders.txt")
  if [ "$HOLDERS" -eq 0 ]; then
    warn "没抓到持有者（dumpsys 输出格式可能因厂商定制而不同）"
  else
    ok "抓到 $HOLDERS 条记录，持有者通常是 com.android.car 或厂商 CarService"
  fi
fi

# ---------- 证书导出 ----------
if [ "$DO_EXTRACT" -eq 1 ]; then
  sec "导出车机平台证书（判断能否用平台签名重签）"
  CERT_DIR="$OUT_DIR/certs"; mkdir -p "$CERT_DIR"
  # framework-res.apk 由平台签名，它的证书 = 平台证书
  for fw in /system/framework/framework-res.apk /system/framework/framework.jar \
            /system/priv-app/CarService/CarService.apk; do
    name=$(echo "$fw" | tr '/' '_')
    if "$ADB" pull "$fw" "$CERT_DIR/$name" >/dev/null 2>&1; then
      ok "已拉取 $fw"
      if [ -n "$KEYTOOL" ]; then
        "$KEYTOOL" -printcert -jarfile "$CERT_DIR/$name" 2>/dev/null \
          | grep -E "Owner:|Issuer:|SHA256:|MD5:" | head -8 | tee "$CERT_DIR/${name}.cert.txt"
      fi
    fi
  done

  sec "导出权限持有者的 APK 与签名证书"
  awk '{print $1}' "$OUT_DIR/permission_holders.txt" 2>/dev/null \
    | grep -v '^$' | sort -u | head -8 > "$OUT_DIR/holder_pkgs.txt"
  while IFS= read -r p; do
    [ -z "$p" ] && continue
    path=$("$ADB" shell "pm path $p" 2>/dev/null | tr -d '\r' | sed 's/^package://' | head -1)
    if [ -z "$path" ]; then warn "$p: pm path 无结果"; continue; fi
    apkname=$(echo "$p" | tr './' '__')
    if "$ADB" pull "$path" "$CERT_DIR/$apkname.apk" >/dev/null 2>&1; then
      ok "$p -> $path"
      if [ -n "$KEYTOOL" ]; then
        "$KEYTOOL" -printcert -jarfile "$CERT_DIR/$apkname.apk" 2>/dev/null \
          | grep -E "Owner:|Issuer:|SHA256:" | head -6 | tee "$CERT_DIR/$apkname.cert.txt"
      fi
    else
      warn "$p: 拉取失败（可能无读权限，试试 adb root）"
    fi
  done < "$OUT_DIR/holder_pkgs.txt"

  sec "查找车机上的平台私钥（通常不存在，仅确认）"
  "$ADB" shell "find /system /vendor /oem -name 'platform.pk8' -o -name 'platform.x509.pem' 2>/dev/null" \
    | tr -d '\r' | tee "$OUT_DIR/platform_keys.txt"
  if [ ! -s "$OUT_DIR/platform_keys.txt" ]; then
    warn "车机上没有平台私钥（正常：私钥只在编译服务器）"
    info "若 framework-res.apk 的证书是 AOSP testkey（Owner 含 Android Open Source Project），"
    info "可从 https://android.googlesource.com/platform/build/+/master/target/product/security/ 下载对应 testkey 重签 APK。"
  fi
  ok "证书资料已保存到 $CERT_DIR"
fi

# ---------- 尝试 grant ----------
if [ "$DO_GRANT" -eq 1 ]; then
  sec "尝试 adb pm grant"
  "$ADB" shell "pm grant $PKG $PERM" 2>&1 | tr -d '\r' | tee "$OUT_DIR/grant_result.txt"
  if "$ADB" shell "dumpsys package $PKG" 2>/dev/null | grep -qi "$PERM.*granted=true"; then
    ok "授权成功！现在启动应用即可读到实时车速"
  else
    warn "未生效。signature|privileged 权限无法通过 pm grant 授予，请走平台签名或 priv-app 白名单。"
  fi
fi

# ---------- root 检查 ----------
if [ "$DO_ROOT" -eq 1 ]; then
  sec "检查 adb root"
  "$ADB" root 2>&1 | tr -d '\r' | tee "$OUT_DIR/adb_root.txt"
  ID=$("$ADB" shell id 2>/dev/null | tr -d '\r')
  info "adb shell id = $ID"
  case "$ID" in *uid=0*) ok "root 可用 → 可走 priv-app 白名单方案（--privapp）" ;;
    *) warn "root 不可用（量产车机常见）→ 只能走平台签名方案" ;;
  esac
fi

# ---------- priv-app 安装（危险） ----------
if [ "$DO_PRIVAPP" -eq 1 ]; then
  sec "priv-app 安装（会修改车机 /system）"
  ID=$("$ADB" shell id 2>/dev/null | tr -d '\r')
  case "$ID" in
    *uid=0*) ;;
    *) err "没有 root，无法安装 priv-app。请先确认 adb root 成功。"; exit 1 ;;
  esac
  if [ ! -f "$APK" ]; then err "APK 不存在: $APK"; exit 1; fi

  printf "  ${C_R}⚠️ 此操作非常危险，可能导致不可逆的数据丢失！${C_0}\n"
  info "将向车机写入："
  info "  /system/priv-app/X3PSpeedOverlay/X3PSpeedOverlay.apk"
  info "  /system/etc/permissions/x3p-speedoverlay-priv.xml"
  info "并在最后重启车机。请确认车机允许系统分区修改、且已备份。"
  printf "  输入 YES 继续（其他任意输入取消）: "
  read -r CONFIRM
  [ "$CONFIRM" != "YES" ] && { warn "已取消，车机未被修改"; exit 0; }

  "$ADB" remount 2>&1 | tr -d '\r'
  "$ADB" shell "mkdir -p /system/priv-app/X3PSpeedOverlay"
  "$ADB" push "$APK" /system/priv-app/X3PSpeedOverlay/X3PSpeedOverlay.apk 2>&1 | tr -d '\r'
  "$ADB" shell "chmod 644 /system/priv-app/X3PSpeedOverlay/X3PSpeedOverlay.apk"

  WL="$OUT_DIR/x3p-speedoverlay-priv.xml"
  cat > "$WL" <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<permissions>
    <privapp-permissions package="com.x3p.speedoverlay">
        <permission name="android.car.permission.CAR_DYNAMICS_STATE"/>
    </privapp-permissions>
</permissions>
EOF
  "$ADB" push "$WL" /system/etc/permissions/x3p-speedoverlay-priv.xml 2>&1 | tr -d '\r'
  "$ADB" shell "chmod 644 /system/etc/permissions/x3p-speedoverlay-priv.xml"
  ok "已写入 APK 与权限白名单"
  warn "即将重启车机。重启后打开应用，车速应显示 LIVE。"
  printf "  输入 REBOOT 确认重启（其他任意输入则稍后手动重启）: "
  read -r RCONF
  [ "$RCONF" = "REBOOT" ] && "$ADB" reboot
fi

sec "完成"
info "诊断资料目录: $OUT_DIR"
info "下一步建议："
info "  ① 若 --extract 抓到的平台证书是 AOSP testkey → 下载对应 testkey 重签 APK"
info "  ② 若 --check-root 显示 root 可用 → bash tools/grab_car_dynamics_permission.sh --privapp"
info "  ③ 若车机厂商提供 VirtualCar SDK → 改走 SDK 通道（见 docs/signal-mapping.md）"
info ""
info "注意：重装 APK 后包名需保持一致（com.x3p.speedoverlay），否则白名单失效。"
