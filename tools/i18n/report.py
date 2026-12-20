#!/usr/bin/env python3
"""Translation completeness report: writes tools/i18n/REPORT.md.

For each interface language: how many of the app's texts (tools/i18n/extract.py) have a translation in
port/app/i18n/strings.txt, split into short labels and longer texts, and the list of texts still shown in English.
Arabic and English come from the code itself (L.t(arabic, english)) and are complete by construction; the test
tests/launcher/I18nTest.java fails if any text lacks its Arabic form.
Run: python3 tools/i18n/report.py
"""
import os, sys, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import extract

HERE = os.path.dirname(os.path.abspath(__file__))
TABLE = os.path.join(HERE, "..", "..", "port", "app", "i18n", "strings.txt")
NAMES = {"zh-Hans": "Chinese (Simplified) 简体中文", "zh-Hant": "Chinese (Traditional) 繁體中文", "fr": "French Français",
         "de": "German Deutsch", "it": "Italian Italiano", "ja": "Japanese 日本語", "ko": "Korean 한국어", "pl": "Polish Polski",
         "pt": "Portuguese Português", "ru": "Russian Русский", "es": "Spanish Español"}

def table():
    header, rows = None, {}
    for line in open(TABLE, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line.strip() or line.startswith("#"):
            continue
        cells = line.split(" | ")
        if header is None:
            header = cells
            continue
        rows[cells[0].strip()] = dict(zip(header[1:], cells[1:]))
    return header[1:], rows

def main():
    found, _ = extract.scan()
    texts = {}                  # {english as the table keys it (without surrounding spaces): (kind, first place)}
    for en, where in found.items():
        if en.strip():
            texts.setdefault(en.strip(), (extract.kind(en.strip()), where[0]))
    codes, rows = table()
    kinds = collections.Counter(k for k, _ in texts.values())
    out = ["# Translation completeness report", "",
           "Made by `tools/i18n/report.py` from the code (`L.t` calls) and `port/app/i18n/strings.txt`. Do not edit by hand.", "",
           f"The app shows **{len(texts)}** distinct texts: {kinds['label']} short labels (buttons, titles, settings names,"
           f" states) and {kinds['text']} longer texts (instructions, explanations, error messages).", "",
           "| Language | Translated | Labels | Longer texts | Status |", "|---|---|---|---|---|",
           f"| Arabic العربية (right to left) | {len(texts)} of {len(texts)} (100%) | {kinds['label']} of {kinds['label']} | {kinds['text']} of {kinds['text']} | Complete, in the code |",
           f"| English | {len(texts)} of {len(texts)} (100%) | {kinds['label']} of {kinds['label']} | {kinds['text']} of {kinds['text']} | Complete, in the code; the fallback for every other language |"]
    missing = {}
    for c in codes:
        done = {e for e, r in rows.items() if r.get(c, "").strip() and e in texts}
        lab = sum(1 for e in done if texts[e][0] == "label")
        txt = len(done) - lab
        missing[c] = sorted(e for e in texts if e not in done)
        out.append(f"| {NAMES[c]} | {len(done)} of {len(texts)} ({round(100 * len(done) / len(texts))}%) | {lab} of {kinds['label']} | {txt} of {kinds['text']} | Partial: AI-drafted, not reviewed by a native speaker |")
    stale = sorted(e for e in rows if e not in texts)
    out += ["", "## What is translated, and why the rest is not", "",
            "- The eleven languages beyond Arabic and English have the **interface names**: pages, tabs, buttons, states, the"
            " settings' names, the touch editor, Button Toggle, the edition folders, saves and updates.",
            "- **Instructions, explanations and error messages stay in English** in those languages until a native speaker has"
            " reviewed a translation: a wrong instruction about game files or saves could cause harm. The language picker marks"
            " these languages \"· partial\".",
            "- A text with no translation, an empty cell or a missing table is shown in English, never blank (tested).",
            "- Two texts are not translatable yet: the in-game pause menu's **Exit Game** (drawn by the game screen) and the"
            " update page's sentence that contains the repository name (built from pieces at run time).", "",
            f"Stale rows (a key the code no longer shows): **{len(stale)}**" + ("" if not stale else ": " + ", ".join(stale)), "",
            "## Texts shown in English in the partial languages", "",
            "The same list for all eleven (each has the same rows). Labels first, then longer texts; \\n marks a line break.", ""]
    first = missing[codes[0]]
    same = all(missing[c] == first for c in codes)
    if not same:
        out.append("(The lists differ between languages; showing the first.)")
    for kind in ("label", "text"):
        items = [e for e in first if texts[e][0] == kind]
        out += [f"### {'Labels' if kind == 'label' else 'Longer texts'} ({len(items)})", ""]
        for e in items:
            out.append("- `" + e.replace("\n", "\\n").replace("`", "'") + "` — " + texts[e][1])
        out.append("")
    open(os.path.join(HERE, "REPORT.md"), "w", encoding="utf-8", newline="\n").write("\n".join(out))
    print(f"REPORT.md: {len(texts)} texts, {len(rows)} rows, stale {len(stale)}")

if __name__ == "__main__":
    main()
