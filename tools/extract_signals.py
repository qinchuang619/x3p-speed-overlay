#!/usr/bin/env python3
"""从 S56 VHAL 信号映射总表提取车速/档位/限速相关信号。

CSV 结构（引号内含换行，需 csv 模块解析）：
  AVNID, propertyID, AREAID, PropertyValueType, VirtualCarId, Value Description, VirtualCarValue
  propertyID 字段形如 "PERF_VEHICLE_SPEED\n0x11600207"
  VirtualCarId 字段形如 "PERF_VEHICLE_SPEED\n1025"
"""

import csv
import json
import re
import sys
from pathlib import Path

# 关注的信号：车速主信号 + 有效性 + 档位 + 仪表显示车速 + 限速
KEYWORDS = (
    "PERF_VEHICLE_SPEED",
    "PERF_VEHICLE_SPEED_VALID",
    "GEAR_SELECTION",
    "ICM_VEHSPEED_DISP_RESPONE",
    "AP_NAVI_SPEED_LIMIT_VALUE",
    "AP_NAVI_SPEED_LIMIT_UNITS",
)


def split_field(value: str):
    """把 'NAME\n0xHEX' 或 'NAME\n123' 拆成 (name, code)。"""
    if not value:
        return "", ""
    parts = [p.strip() for p in value.splitlines() if p.strip()]
    if len(parts) == 1:
        return parts[0], ""
    # 最后一段是编码（十六进制或十进制）
    return "\n".join(parts[:-1]), parts[-1]


def parse(csv_path: Path):
    rows = []
    with csv_path.open("r", encoding="utf-8-sig", newline="") as f:
        reader = csv.reader(f)
        header = next(reader)
        for raw in reader:
            if len(raw) < 7:
                continue
            name, prop_hex = split_field(raw[1])
            vname, virtual_id = split_field(raw[4])
            rows.append({
                "avnid": raw[0].strip(),
                "name": name or vname,
                "property_id": prop_hex,
                "area_id": raw[2].strip(),
                "value_type": raw[3].strip(),
                "virtual_car_id": virtual_id,
                "value_desc": " ".join(x.strip() for x in raw[5].splitlines()),
                "virtual_value": " ".join(x.strip() for x in raw[6].splitlines()),
            })
    return header, rows


def main():
    if len(sys.argv) < 2:
        print("usage: extract_signals.py <csv_path> [out_json]")
        sys.exit(1)
    csv_path = Path(sys.argv[1])
    out_json = Path(sys.argv[2]) if len(sys.argv) > 2 else csv_path.parent / "speed_signals.json"

    header, rows = parse(csv_path)
    selected = {}
    for r in rows:
        for kw in KEYWORDS:
            if r["name"] == kw:
                # 同一个信号 AVNID 0x86/0x84 会出现两次，保留 0x84（读）优先
                if kw not in selected or r["avnid"] == "0x84":
                    selected[kw] = r
                break

    result = {
        "source": str(csv_path.name),
        "header": header,
        "total_rows": len(rows),
        "signals": selected,
    }
    out_json.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"parsed {len(rows)} rows, selected {len(selected)} signals -> {out_json}")
    for kw in KEYWORDS:
        r = selected.get(kw)
        if r:
            print(f"  {kw:32s} prop={r['property_id']:10s} vcid={r['virtual_car_id']:6s} type={r['value_type']}")
        else:
            print(f"  {kw:32s} [NOT FOUND]")
    return result


if __name__ == "__main__":
    main()
