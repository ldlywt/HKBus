#!/usr/bin/env python3
"""Generate Simplified Chinese (zh-hans) resources offline with OpenCC.

Outputs:
  - src/i18n/zhHans.ts       char map + phrase overrides for runtime
                             conversion of data names (stops/destinations)
  - "zh-hans" block inside   UI strings converted from the zh (Traditional)
    src/i18n/translation.js  resource / Traditional keys

Usage:
  pip install opencc-python-reimplemented
  python3 scripts/generate-zh-hans.py

Run this after adding new UI strings so zh-hans stays complete.
The generated files are committed; the app itself has no OpenCC dependency.
"""

import json
import subprocess
import sys
from pathlib import Path

try:
    from opencc import OpenCC
except ImportError:
    sys.exit("pip install opencc-python-reimplemented first")

ROOT = Path(__file__).resolve().parent.parent
cc = OpenCC("t2s")

PHRASES = {
    "機場快綫": "机场快线", "荃灣綫": "荃湾线", "觀塘綫": "观塘线",
    "港島綫": "港岛线", "東鐵綫": "东铁线", "屯馬綫": "屯马线",
    "將軍澳綫": "将军澳线", "東涌綫": "东涌线", "迪士尼綫": "迪士尼线",
    "南港島綫": "南港岛线", "綫": "线",
    "專線小巴": "专线小巴", "嶼巴": "屿巴", "輕鐵": "轻铁", "港鐵": "港铁",
    "渡輪": "渡轮", "碼頭": "码头", "機場": "机场",
    "彌敦道": "弥敦道", "窩打老道": "窝打老道", "將軍澳": "将军澳",
    "調景嶺": "调景岭", "鰂魚涌": "鲗鱼涌", "筲箕灣": "筲箕湾",
    "堅尼地城": "坚尼地城", "西營盤": "西营盘", "長沙灣": "长沙湾",
    "大窩口": "大窝口", "鑽石山": "钻石山", "黃大仙": "黄大仙",
    "宋皇臺": "宋皇台", "顯徑": "显径", "恆安": "恒安", "烏溪沙": "乌溪沙",
    "馬鞍山": "马鞍山", "車公廟": "车公庙",
    "頭髮": "头发", "乾燥": "干燥", "麵包": "面包", "裡面": "里面",
    "後面": "后面", "麼": "么", "這": "这", "個": "个",
}


def char_pairs():
    chars = [chr(c) for c in range(0x3400, 0x4DC0)] + [
        chr(c) for c in range(0x4E00, 0xA000)
    ]
    conv = cc.convert("\n".join(chars)).split("\n")
    assert len(conv) == len(chars)
    # BMP only: astral-plane results would break UTF-16 index alignment
    # between the two lookup strings in JS.
    return sorted(
        (a, b)
        for a, b in zip(chars, conv)
        if a != b and len(b) == 1 and ord(b) <= 0xFFFF
    )


def chunk(s, n=60):
    parts = [s[i : i + n] for i in range(0, len(s), n)]
    return " +\n".join(f'  "{p}"' for p in parts)


def write_zh_hans_ts():
    pairs = char_pairs()
    keys = "".join(k for k, _ in pairs)
    vals = "".join(v for _, v in pairs)
    phrase_lines = ",\n".join(f'  "{k}": "{v}"' for k, v in PHRASES.items())
    out = f'''// Simplified Chinese conversion, generated offline with OpenCC (t2s).
// Regenerate with scripts/generate-zh-hans.py — do not edit the tables by hand.
// Runtime cost: two lookup strings (~{len(keys)} char pairs) + phrase overrides,
// no extra dependency. Phrase-level ambiguities beyond the overrides fall back
// to per-character conversion.

const TRADITIONAL =
{chunk(keys)};
const SIMPLIFIED =
{chunk(vals)};

const charMap = new Map<string, string>();
const traditionalChars = Array.from(TRADITIONAL);
const simplifiedChars = Array.from(SIMPLIFIED);
for (let i = 0; i < traditionalChars.length; i++) {{
  charMap.set(traditionalChars[i], simplifiedChars[i]);
}}

const PHRASES: Record<string, string> = {{
{phrase_lines},
}};
const phraseKeys = Object.keys(PHRASES).sort((a, b) => b.length - a.length);

const cache = new Map<string, string>();

export const toSimplified = (text: string): string => {{
  if (!text) return text;
  const cached = cache.get(text);
  if (cached !== undefined) return cached;
  let result = text;
  for (const key of phraseKeys) {{
    if (result.includes(key)) result = result.split(key).join(PHRASES[key]);
  }}
  result = Array.from(result, (ch) => charMap.get(ch) ?? ch).join("");
  if (cache.size > 5000) cache.clear();
  cache.set(text, result);
  return result;
}};

export type LocalizedText = {{ zh?: string; en?: string }} | null | undefined;

/** Pick a data name (stop / destination / remark ...) for the UI language. */
export const localize = (obj: LocalizedText, language: string): string => {{
  if (!obj) return "";
  if (language === "en") return obj.en ?? obj.zh ?? "";
  const zh = obj.zh ?? obj.en ?? "";
  if (language === "zh-hans") {{
    // URLs and ids must not be rewritten
    return /^https?:\\/\\//.test(zh) ? zh : toSimplified(zh);
  }}
  return zh;
}};

export const localizeList = (
  obj: {{ zh?: string[]; en?: string[] }} | null | undefined,
  language: string
): string[] => {{
  if (!obj) return [];
  if (language === "en") return obj.en ?? obj.zh ?? [];
  const zh = obj.zh ?? obj.en ?? [];
  return language === "zh-hans" ? zh.map(toSimplified) : zh;
}};
'''
    (ROOT / "src/i18n/zhHans.ts").write_text(out, encoding="utf-8")
    print(f"zhHans.ts: {len(pairs)} char pairs")


def write_translation_block():
    dump = subprocess.run(
        [
            "node",
            "-e",
            "import('./src/i18n/translation.js')"
            ".then(m=>console.log(JSON.stringify(m.default)))",
        ],
        cwd=ROOT,
        capture_output=True,
        text=True,
        check=True,
    ).stdout
    resources = json.loads(dump)
    en = resources["en"]["translation"]
    zh = resources.get("zh", {}).get("translation", {})
    hans = {}
    for key in list(en) + [k for k in zh if k not in en]:
        # Prefer the Traditional value; keys that are Traditional text
        # themselves (no zh entry) convert the key.
        source = zh.get(key, key)
        hans[key] = (
            source if source.startswith("http") else cc.convert(source)
        )
    lines = ",\n".join(
        f"      {json.dumps(k, ensure_ascii=False)}: "
        f"{json.dumps(v, ensure_ascii=False)}"
        for k, v in hans.items()
    )
    block = (
        '  // Generated by scripts/generate-zh-hans.py (OpenCC t2s) — '
        "do not edit by hand.\n"
        '  "zh-hans": {\n    translation: {\n' + lines + ",\n    },\n  },\n"
    )
    path = ROOT / "src/i18n/translation.js"
    text = path.read_text(encoding="utf-8")
    # Drop any previous generated block, then insert before the closing "};"
    start = text.find("  // Generated by scripts/generate-zh-hans.py")
    if start != -1:
        end = text.find("\n};", start)
        text = text[:start] + text[end + 1 :]
    marker = "\n};\n"
    idx = text.rfind(marker)
    assert idx != -1
    text = text[: idx + 1] + block + text[idx + 1 :]
    path.write_text(text, encoding="utf-8")
    print(f"translation.js: zh-hans {len(hans)} strings")


if __name__ == "__main__":
    write_zh_hans_ts()
    write_translation_block()
