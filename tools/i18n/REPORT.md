# Translation completeness report

Made by `tools/i18n/report.py` from the code (`L.t` and `L.pair` calls) and `port/app/i18n/strings.txt`. Do not edit by hand.

The app shows **1000** distinct texts: 717 short labels (buttons, titles, settings names, states) and 283 longer texts (instructions, explanations, error messages).

| Language | Translated | Labels | Longer texts | Status |
|---|---|---|---|---|
| Arabic العربية (right to left) | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete, in the code |
| English | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete, in the code; the fallback for every other language |
| Chinese (Simplified) 简体中文 | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| Chinese (Traditional) 繁體中文 | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| French Français | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| German Deutsch | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| Italian Italiano | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| Japanese 日本語 | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| Korean 한국어 | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| Polish Polski | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| Portuguese Português | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| Russian Русский | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |
| Spanish Español | 1000 of 1000 (100%) | 717 of 717 | 283 of 283 | Complete: AI-drafted, not reviewed by a native speaker |

## Good to know

- The eleven languages beyond Arabic and English were **drafted with an AI assistant and not reviewed by native speakers**. Corrections are welcome, first of all for instructions about game files and saves.
- `tests/launcher/I18nTest.java` fails if any text the code shows lacks a translation in any language. A missing table is shown as English, never blank.
- Not translated on purpose: licences, the run log, Android's own error messages, the trophies' official names, and the names and descriptions of mods made by others.

Stale rows (a key the code no longer shows): **0**
