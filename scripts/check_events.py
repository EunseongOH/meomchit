#!/usr/bin/env python3
"""이용 기록 목록이 앱, 서버, 문서에서 같은지 확인해요. 저장소 맨 위에서 `python3 scripts/check_events.py`로 돌려요.

하나라도 빠지면 서버가 그 이벤트나 속성을 조용히 버려서, 나중에 숫자가 비어 있는 걸 알게 돼요.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
DATA = ROOT / "android/core/data/src/main/kotlin/app/mumchit/core/data"

kotlin = (DATA / "Event.kt").read_text()
app = {}
names = {}
for const, key, props in re.findall(r'^    ([A-Z_]+)\("([a-z_]+)"((?:, "[a-z_]+")*)\),$', kotlin, re.M):
    app[key] = re.findall(r'"([a-z_]+)"', props)
    names[const] = key

server = {k: re.findall(r'"([a-z_]+)"', v) for k, v in
          re.findall(r"^  ([a-z_]+): \[(.*)\],$", (ROOT / "supabase/functions/_shared/events.ts").read_text(), re.M)}

docs = {k: re.findall(r"`([a-z_]+)`", v) for k, v in
        re.findall(r"^\| `([a-z_]+)` \| [^|]* \| ([^|]*) \|$", (ROOT / "docs/events.md").read_text(), re.M)}

errors = []
for where, table in {"서버(_shared/events.ts)": server, "docs/events.md": docs}.items():
    for key in sorted(app.keys() | table.keys()):
        a, b = app.get(key), table.get(key)
        if a is None or b is None:
            errors.append(f"{key}: {'앱(Event.kt)' if a is None else where}에 없어요")
        elif sorted(a) != sorted(b):
            errors.append(f"{key}: 앱은 {a}, {where}는 {b}")

# 앱에서 부르는 곳이 있고, 목록에 있는 속성만 쓰는지
used = set()
for path in (ROOT / "android").glob("**/src/main/**/*.kt"):
    for const in re.findall(r"\bEvent\.([A-Z_]+)\b", path.read_text()):
        used.add(const)
for const in sorted(set(names) - used - set(re.findall(r"Event\.([A-Z_]+)", (DATA / "Track.kt").read_text()))):
    errors.append(f"{names[const]}: 앱에서 남기는 곳이 없어요")

# 멈칫 화면 기록만 지우는 목록
pause = [names[c] for c in re.findall(r"[A-Z_]+", re.search(r"PAUSE = setOf\((.*)\)", kotlin).group(1))]
migrations = "".join(p.read_text() for p in sorted((ROOT / "supabase/migrations").glob("*.sql")))
sql = re.findall(r"p_pause_only or name in \((.*?)\)", migrations)[-1]
if sorted(pause) != sorted(re.findall(r"'([a-z_]+)'", sql)):
    errors.append(f"멈칫 화면 기록: 앱은 {pause}, 서버(events_forget)는 {sql}")

if not app:
    errors.append("Event.kt에서 이벤트를 읽지 못했어요")
print("\n".join(errors) if errors else f"이벤트 {len(app)}개가 모두 맞아요")
sys.exit(1 if errors else 0)
