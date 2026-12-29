# -*- coding: utf-8 -*-
"""Merge supplement_ocr.json into extracted.json (dedupe by lemma / verb+prep)."""

from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent
BASE = ROOT / "extracted.json"
SUP = ROOT / "supplement_ocr.json"


def norm_inf(s: str) -> str:
    return (
        s.replace("|", "")
        .replace(" (sich)", "")
        .replace("(sich)", "")
        .strip()
        .lower()
    )


def merge_verbs(base: list[dict], extra: list[dict]) -> tuple[list[dict], int]:
    by_key: dict[str, dict] = {}
    for v in base:
        by_key[norm_inf(v["infinitiv"])] = dict(v)
    added = 0
    for v in extra:
        k = norm_inf(v["infinitiv"])
        if k not in by_key:
            by_key[k] = dict(v)
            added += 1
            continue
        cur = by_key[k]
        # Fill missing fields / prefer supplement zh / aux / forms when richer
        for field in ("praeteritum", "partizip_ii", "aux", "zh", "praesens_3sg", "perfekt"):
            if v.get(field) and not cur.get(field):
                cur[field] = v[field]
        if v.get("zh") and (not cur.get("zh") or len(v["zh"]) > len(cur.get("zh") or "")):
            cur["zh"] = v["zh"]
        if v.get("partizip_ii_alt"):
            cur["partizip_ii_alt"] = v["partizip_ii_alt"]
        if v.get("separable") is not None:
            cur["separable"] = v["separable"]
        # Prefer correct forms from supplement when base missing prat/part
        if v.get("praeteritum") and not cur.get("praeteritum"):
            cur["praeteritum"] = v["praeteritum"]
        if v.get("partizip_ii") and not cur.get("partizip_ii"):
            cur["partizip_ii"] = v["partizip_ii"]
        if v.get("aux") and not cur.get("aux"):
            cur["aux"] = v["aux"]
        by_key[k] = cur
    out = sorted(by_key.values(), key=lambda x: norm_inf(x["infinitiv"]))
    return out, added


def merge_preps(base_case: list[dict], extra_case: list[dict]) -> tuple[list[dict], int]:
    by_key: dict[tuple[str, str], dict] = {}
    for p in base_case:
        by_key[(p["verb"].lower(), p["prep"].lower())] = dict(p)
    added = 0
    for p in extra_case:
        k = (p["verb"].lower(), p["prep"].lower())
        if k not in by_key:
            by_key[k] = dict(p)
            added += 1
        else:
            cur = by_key[k]
            if p.get("zh") and not cur.get("zh"):
                cur["zh"] = p["zh"]
            if p.get("example_de") and not cur.get("example_de"):
                cur["example_de"] = p["example_de"]
            # Prefer correct case label from supplement
            if p.get("case"):
                cur["case"] = p["case"]
            by_key[k] = cur
    out = sorted(by_key.values(), key=lambda x: (x["verb"].lower(), x["prep"].lower()))
    return out, added


def main() -> None:
    base = json.loads(BASE.read_text(encoding="utf-8"))
    sup = json.loads(SUP.read_text(encoding="utf-8"))

    verbs, v_added = merge_verbs(base["irregular_verbs"], sup["irregular_verbs"])
    akk, a_added = merge_preps(
        base["verbs_with_prepositions"]["akkusativ"],
        sup["verbs_with_prepositions"]["akkusativ"],
    )
    dat, d_added = merge_preps(
        base["verbs_with_prepositions"]["dativ"],
        sup["verbs_with_prepositions"]["dativ"],
    )

    # Fix known case mistakes in older extract: von/aus take Dativ
    akk_fixed = []
    for p in akk:
        if p["verb"] == "abhalten" and p["prep"] == "von":
            continue  # drop from Akk; Dat copy wins
        if p["verb"] == "bestehen" and p["prep"] == "aus":
            continue
        akk_fixed.append(p)

    base["irregular_verbs"] = verbs
    base["verbs_with_prepositions"]["akkusativ"] = akk_fixed
    base["verbs_with_prepositions"]["dativ"] = dat
    base["irregular_verb_count"] = len(verbs)
    base["preposition_verb_count"] = len(akk_fixed) + len(dat)
    base["source"] = (
        "不规则变化动词和介词搭配/*.jpg + 补充/*.jpg + 情态动词.jpg"
    )
    base["note"] = (
        "不规则动词与介词搭配（A1–B1 手册列表）+ 情态动词（排除 mögen/möchten）。"
        "补充页已合并；abhalten+von / bestehen+aus 归 Dat。"
    )

    BASE.write_text(json.dumps(base, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(
        f"merged → irregular={len(verbs)} (+{v_added} new), "
        f"prep_akk={len(akk_fixed)} (+{a_added}), "
        f"prep_dat={len(dat)} (+{d_added}), "
        f"prep_total={len(akk_fixed)+len(dat)}"
    )


if __name__ == "__main__":
    main()
