#!/usr/bin/env python3
"""앱 문구가 언어마다 빠짐없이 있는지 확인해요. 저장소 맨 위에서 `python3 scripts/check_strings.py`로 돌려요.

values는 영어(다른 모든 언어의 기본값), values-ko는 한국어, values-ja는 일본어예요.
- 세 언어의 이름, 배열 길이, 끼워 넣는 값(%1$s 같은 자리)이 같아야 해요.
- 앱을 합칠 때 이름이 같은 문구는 하나만 남아요. 그래서 모듈끼리 이름이 같으면 내용도 같아야 해요.
"""
import collections
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent / "android"
LANGS = {"en": "values", "ko": "values-ko", "ja": "values-ja"}
HANGUL = re.compile("[가-힣]")
KANA = re.compile("[ぁ-ヿ]")
# 그 언어의 화면에는 나오지 않거나, 원문 그대로 보여 줘야 하는 문구
ORIGINAL = re.compile("^(pack_.*_quote|guardian_.*)$")


def load(path):
    out = {}
    for e in ET.parse(path).getroot():
        items = [i.text or "" for i in e] if e.tag == "string-array" else [e.text or ""]
        out[e.get("name")] = (e.tag, items, e.get("translatable") != "false")
    return out


def args(text):
    return sorted(set(re.findall(r"%(\d\$)?[0-9]*([ds])", text)))


errors = []
seen = collections.defaultdict(dict)
for base in sorted(ROOT.glob("**/src/main/res/values/strings.xml")):
    res = base.parent.parent
    module = str(res.relative_to(ROOT)).split("/src/")[0]
    tables = {}
    for lang, folder in LANGS.items():
        path = res / folder / "strings.xml"
        if not path.exists():
            errors.append(f"{module}: {folder}/strings.xml이 없어요")
            continue
        tables[lang] = load(path)
        for name, (_, items, _) in tables[lang].items():
            seen[(lang, name)][module] = items
            if ORIGINAL.match(name):
                continue
            if lang != "ko" and any(HANGUL.search(i) for i in items):
                errors.append(f"{module} {name}: {lang} 문구에 한글이 있어요")
            if lang == "en" and any(KANA.search(i) for i in items):
                errors.append(f"{module} {name}: en 문구에 일본어가 있어요")
    english = {n: v for n, v in tables.get("en", {}).items() if v[2]}
    for lang in ("ko", "ja"):
        table = tables.get(lang, {})
        for name in sorted(english.keys() - table.keys()):
            errors.append(f"{module} {name}: {lang} 문구가 없어요")
        for name in sorted(table.keys() - english.keys()):
            errors.append(f"{module} {name}: {lang}에만 있어요")
        for name in sorted(table.keys() & english.keys()):
            a, b = english[name][1], table[name][1]
            if len(a) != len(b):
                errors.append(f"{module} {name}: en과 {lang}의 개수가 달라요")
            elif [args(i) for i in a] != [args(i) for i in b]:
                errors.append(f"{module} {name}: en과 {lang}의 끼워 넣는 값이 달라요")

for (lang, name), modules in sorted(seen.items()):
    if len({tuple(v) for v in modules.values()}) > 1:
        errors.append(f"{name}: {', '.join(modules)}의 {lang} 문구가 서로 달라요. 이름을 나눠 주세요")

# 준비된 표현은 번호로 저장해서, 글을 따로 가진 웹과 서버도 순서까지 같아야 해요.
REPO = ROOT.parent
for file, kinds in {"web/api/invite.js": ["bet"], "supabase/functions/_shared/presets.ts": ["cheer", "bet"]}.items():
    source = (REPO / file).read_text()
    for lang in LANGS:
        for kind in kinds:
            items = seen[(lang, f"{kind}_presets")]["core/account"]
            if "[" + ", ".join(f'"{i}"' for i in items) + "]" not in source:
                errors.append(f"{file}: {lang} {kind}_presets가 앱과 달라요")

print("\n".join(errors) or "문구가 모두 맞아요")
sys.exit(1 if errors else 0)
