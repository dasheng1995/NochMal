# -*- coding: utf-8 -*-
"""Build drill .deword pack(s) from extracted.json with embedded quiz fields.

Each card may include:
  "quiz": {
    "type": "meaning|forms|prep|modal|contrast",
    "prompt": "...",
    "options": ["...", "...", "...", "..."],
    "answer_index": 0,
    "explain": "..."
  }

App 1.3+ uses quiz.* when present; no audio / no images required.
"""

from __future__ import annotations

import hashlib
import json
import random
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SRC = ROOT / "extracted.json"
OUT_DIR = ROOT / "packs"
WORK_DIR = ROOT / "_drill_pack_work"
RNG = random.Random(42)

FALLBACK_ZH = {
    "abwaschen": "洗干净（餐具等）",
    "anfangen": "开始",
    "angeben": "说明；吹牛",
    "anrufen": "打电话",
    "aufschreiben": "记下来",
    "aufstehen": "起床；站起来",
    "auftragen": "涂抹；端上（菜）",
    "ausschlafen": "睡够；睡懒觉",
    "backen": "烘烤",
    "beginnen": "开始",
    "bekommen": "得到",
    "bieten": "提供",
    "bitten": "请求",
    "braten": "煎；烤",
    "bringen": "带来",
    "denken": "想；认为",
    "dürfen": "被允许；可以",
    "einfallen": "突然想起；倒塌",
    "eingeben": "输入",
    "einladen": "邀请",
    "einziehen": "迁入；吸入",
    "empfehlen": "推荐",
    "enthalten": "包含",
    "entscheiden": "决定",
    "entstehen": "产生；形成",
    "erfahren": "得知；经历",
    "erkennen": "认出；认识到",
    "essen": "吃",
    "fahren": "乘车；驾驶",
    "finden": "找到",
    "fliegen": "飞",
    "fressen": "（动物）吃",
    "geben": "给",
    "geboren werden / gebären": "出生；生育",
    "gefallen": "使喜欢",
    "gehen": "走；去",
    "genießen": "享受",
    "gewinnen": "赢得",
    "gießen": "浇；倒",
    "haben": "有",
    "halten": "拿着；保持；认为",
    "hängen": "挂；悬挂",
    "heißen": "名叫；意味着",
    "helfen": "帮助",
    "herausfinden": "查明；弄清",
    "herunterladen": "下载",
    "hinfahren": "开车/乘车去那里",
    "hinfallen": "摔倒",
    "hingehen": "去那里",
    "hinkommen": "到达那里",
    "hinterlassen": "留下；遗留",
    "hochladen": "上传",
    "kennen": "认识；熟悉",
    "klingen": "听起来",
    "kommen": "来",
    "können": "能够；会",
    "krankschreiben": "开病假条",
    "laden": "装载；充电",
    "laufen": "跑；行走",
    "leidtun": "感到抱歉",
    "leihen": "借出；借入",
    "lesen": "读",
    "liegen": "躺；位于",
    "lügen": "说谎",
    "mitbringen": "带来",
    "mithelfen": "帮忙",
    "mitkommen": "一起来",
    "mitnehmen": "带走；捎上",
    "mögen": "喜欢",
    "müssen": "必须",
    "nachdenken": "思考",
    "nachsehen": "查看；查阅",
    "nachsprechen": "跟读",
    "nehmen": "拿；取",
    "nennen": "称呼；命名",
    "raten": "建议；猜测",
    "rausbringen": "弄出去；出版",
    "recht haben": "说得对",
    "rennen": "奔跑",
    "riechen": "闻；散发气味",
    "schaffen": "创造；（弱变）完成",
    "scheinen": "似乎；照耀",
    "schlafen": "睡觉",
    "schließen": "关闭；结束",
    "schneiden": "切；剪",
    "schreiben": "写",
    "schwimmen": "游泳",
    "sehen": "看见",
    "sein": "是",
    "singen": "唱",
    "sitzen": "坐",
    "sitzenbleiben": "留级；继续坐着",
    "sollen": "应当",
    "sprechen": "说；交谈",
    "stattfinden": "举行；发生",
    "stehen": "站；位于",
    "steigen": "上升；登上",
    "sterben": "死亡",
    "streichen": "涂；删除",
    "streiten": "争吵",
    "teilnehmen": "参加",
    "tragen": "携带；穿",
    "treffen": "遇见；击中",
    "trinken": "喝",
    "tun": "做",
    "übernehmen": "接管；承担",
    "übertreiben": "夸张",
    "überweisen": "转账",
    "umsteigen": "换乘",
    "umziehen": "搬家；更衣",
    "unterhalten (sich)": "聊天；娱乐",
    "verbringen": "度过（时间）",
    "vergessen": "忘记",
    "vergleichen": "比较",
    "verlassen": "离开",
    "verlieren": "失去；输掉",
    "versprechen": "承诺",
    "verstehen": "理解",
    "vertragen": "忍受；合得来",
    "wachsen": "生长",
    "waschen": "洗",
    "wegbringen": "带走；送走",
    "weglaufen": "跑开",
    "wegwerfen": "扔掉",
    "wehtun (sich)": "疼痛；弄痛",
    "werden": "变成；将成为",
    "werfen": "扔",
    "wiegen": "称重；重达",
    "wissen": "知道",
    "wollen": "想要",
    "ziehen": "拉；移动",
    "zurückfahren": "驶回",
    "zurückkommen": "回来",
    "zurückrufen": "回电话；召回",
}

PERSON_ORDER = [
    ("ich", "ich"),
    ("du", "du"),
    ("er_es_sie", "er/es/sie"),
    ("wir", "wir"),
    ("ihr", "ihr"),
    ("sie_Sie", "sie/Sie"),
]

COMMON_PREPS = [
    "an", "auf", "aus", "bei", "für", "in", "mit", "nach", "über", "um", "von", "vor", "zu"
]


def gloss_for(v: dict) -> str | None:
    zh = (v.get("zh") or "").strip()
    if zh:
        return zh
    return FALLBACK_ZH.get(v["infinitiv"])


def pick_distractors(correct: str, pool: list[str], k: int = 3) -> list[str]:
    seen = {correct}
    out: list[str] = []
    candidates = [x for x in pool if x and x not in seen]
    RNG.shuffle(candidates)
    for x in candidates:
        if x in seen:
            continue
        seen.add(x)
        out.append(x)
        if len(out) >= k:
            break
    # pad if needed
    filler = ["（无）", "—", "???"]
    i = 0
    while len(out) < k:
        pad = filler[i % len(filler)] + ("" if i < 3 else str(i))
        if pad not in seen:
            out.append(pad)
            seen.add(pad)
        i += 1
    return out


def make_options(correct: str, pool: list[str]) -> tuple[list[str], int]:
    distractors = pick_distractors(correct, pool, 3)
    options = [correct] + distractors
    # Keep answer_index=0 in file; app shuffles on load.
    return options, 0


def make_card(
    *,
    wid: str,
    rank: int,
    lemma: str,
    def_zh: str,
    quiz_type: str,
    prompt: str,
    options: list[str] | None = None,
    answer_index: int = 0,
    mode: str = "choice",
    blanks: list[dict] | None = None,
    explain: str = "",
    example_de: str = "",
    example_zh: str = "",
    tags: list[str] | None = None,
) -> dict:
    quiz: dict = {
        "type": quiz_type,
        "mode": mode,
        "prompt": prompt,
        "explain": explain,
    }
    if mode == "fill":
        quiz["blanks"] = blanks or []
        quiz["options"] = []
        quiz["answer_index"] = 0
    else:
        quiz["options"] = options or []
        quiz["answer_index"] = answer_index
    return {
        "id": wid,
        "rank": rank,
        "lemma": lemma,
        "speak_lemma": lemma.split()[0][:40],
        "ipa": "",
        "level": "A2",
        "pos": "verb",
        "def_en": "",
        "def_zh": def_zh,
        "def_zh_full": def_zh,
        "example_de": example_de,
        "example_en": "",
        "example_zh": example_zh,
        "audio_word": None,
        "audio_sentence": None,
        "image": {"path": "", "source": "", "query_or_prompt": "", "status": "pending"},
        "tags": tags or [],
        "quiz": quiz,
    }


def content_hash(words: list[dict]) -> str:
    raw = json.dumps(words, ensure_ascii=False, sort_keys=True).encode("utf-8")
    return hashlib.sha256(raw).hexdigest()[:16]


def write_pack(pack_id: str, title: str, notes: str, words: list[dict]) -> Path:
    work = WORK_DIR / pack_id
    work.mkdir(parents=True, exist_ok=True)
    for i, w in enumerate(words, start=1):
        w["rank"] = i
        w["id"] = f"{pack_id}_{i}"

    words_path = work / "words.json"
    words_path.write_text(json.dumps(words, ensure_ascii=False, indent=2), encoding="utf-8")
    manifest = {
        "format": "deword",
        "version": 1,
        "level": "A2",
        "pack_id": pack_id,
        "title": title,
        "word_count": len(words),
        "content_hash": content_hash(words),
        "notes": notes,
        "audio_status": "none",
        "image_status": "none",
        "pack_kind": "drill",
        "source": "extracted.json",
        "requires_app": ">=1.2 (versionCode>=16)",
    }
    (work / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    out = OUT_DIR / f"{pack_id}.deword"
    with zipfile.ZipFile(out, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.write(work / "manifest.json", "manifest.json")
        zf.write(words_path, "words.json")
    return out


def build_all(data: dict) -> list[dict]:
    words: list[dict] = []
    irreg = data["irregular_verbs"]

    gloss_pool = []
    for v in irreg:
        g = gloss_for(v)
        if g:
            gloss_pool.append(g.split("；")[0].strip())

    form_pool = []
    for v in irreg:
        if v.get("praeteritum") and v.get("partizip_ii"):
            form_pool.append(f"{v['praeteritum']} / {v['partizip_ii']}")

    # --- meaning ---
    for v in irreg:
        zh = gloss_for(v)
        if not zh:
            continue
        answer = zh.split("；")[0].strip()
        opts, idx = make_options(answer, gloss_pool)
        aux = v.get("aux") or ""
        explain_parts = []
        if v.get("praeteritum") and v.get("partizip_ii"):
            explain_parts.append(
                f"Prät. {v['praeteritum']}；Part.II {v['partizip_ii']}"
                + (f"（{aux}）" if aux else "")
            )
        words.append(
            make_card(
                wid="x",
                rank=0,
                lemma=v["infinitiv"],
                def_zh=answer,
                quiz_type="meaning",
                prompt=f"{v['infinitiv']} 的意思是？",
                options=opts,
                answer_index=idx,
                explain="；".join(explain_parts),
                example_de=explain_parts[0] if explain_parts else "",
                example_zh=zh,
                tags=["meaning", "irregular"],
            )
        )

    # freuen / beschweren contrasts
    for lemma, answer, prompt, ex_de, explain in [
        (
            "sich freuen über",
            "对已发生的事感到高兴",
            "sich freuen über 表示？",
            "Ich freue mich über das Geschenk.",
            "über = 对已经发生/得到的事高兴；auf = 期待将发生的事",
        ),
        (
            "sich freuen auf",
            "期待即将发生的事",
            "sich freuen auf 表示？",
            "Die Kinder freuen sich auf die Ferien.",
            "auf = 期待；über = 为已发生的事高兴",
        ),
        (
            "sich beschweren über",
            "抱怨某事",
            "sich beschweren über 表示？",
            "Er beschwert sich über die Lehrerin.",
            "über + Akk = 抱怨的内容；bei = 向谁投诉",
        ),
        (
            "sich beschweren bei",
            "向某人投诉",
            "sich beschweren bei 表示？",
            "Du musst dich bei der Chefin beschweren.",
            "bei + Dat = 投诉对象；über = 抱怨内容",
        ),
    ]:
        pool = [
            "对已发生的事感到高兴",
            "期待即将发生的事",
            "抱怨某事",
            "向某人投诉",
            "参加某活动",
            "照顾某人",
        ]
        opts, idx = make_options(answer, pool)
        words.append(
            make_card(
                wid="x",
                rank=0,
                lemma=lemma,
                def_zh=answer,
                quiz_type="meaning",
                prompt=prompt,
                options=opts,
                answer_index=idx,
                explain=explain,
                example_de=ex_de,
                example_zh=answer,
                tags=["meaning", "prep_contrast"],
            )
        )

    for mv in data["modal_verbs"]["verbs"]:
        answer = mv["zh"].split("；")[0].strip()
        pool = [x["zh"].split("；")[0].strip() for x in data["modal_verbs"]["verbs"]] + [
            "喜欢",
            "想要做某事（委婉）",
            "允许别人",
        ]
        opts, idx = make_options(answer, pool)
        words.append(
            make_card(
                wid="x",
                rank=0,
                lemma=mv["infinitiv"],
                def_zh=answer,
                quiz_type="meaning",
                prompt=f"{mv['infinitiv']} 的意思是？",
                options=opts,
                answer_index=idx,
                explain=data["modal_verbs"]["rule_zh"],
                example_de=data["modal_verbs"]["rule_de"],
                example_zh=mv["zh"],
                tags=["meaning", "modal"],
            )
        )

    # --- forms (fill-in; no MCQ) ---
    for v in irreg:
        if not (v.get("praeteritum") and v.get("partizip_ii")):
            continue
        prat = v["praeteritum"]
        part = v["partizip_ii"]
        answer = f"{prat} / {part}"
        aux = v.get("aux") or "haben"
        zh = gloss_for(v) or ""
        part_answers = [part] + list(v.get("partizip_ii_alt") or [])
        words.append(
            make_card(
                wid="x",
                rank=0,
                lemma=v["infinitiv"],
                def_zh=answer,
                quiz_type="forms",
                mode="fill",
                prompt=f"{v['infinitiv']} → 写出 Präteritum 与 Partizip II",
                blanks=[
                    {"label": "Präteritum", "answers": [prat]},
                    {"label": "Partizip II", "answers": part_answers},
                ],
                explain=f"助动词 {aux}" + (f"；{zh}" if zh else ""),
                example_de=f"正确答案：{answer}（{aux}）",
                example_zh=zh,
                tags=["forms", "irregular", "fill"],
            )
        )

    # --- prep ---
    prep_answers = []
    prep_items = []
    for case_key, case_label in (("akkusativ", "Akk"), ("dativ", "Dat")):
        for item in data["verbs_with_prepositions"][case_key]:
            prep_items.append((item, case_label))
            prep_answers.append(item["prep"])

    for item, case_label in prep_items:
        verb = item["verb"]
        prep = item["prep"]
        ex = item.get("example_de") or ""
        if ex and f" {prep} " in f" {ex} ":
            prompt = ex.replace(f" {prep} ", " ___ ", 1)
        else:
            prompt = f"{verb} + ___ （{case_label}）"
        opts, idx = make_options(prep, COMMON_PREPS + prep_answers)
        words.append(
            make_card(
                wid="x",
                rank=0,
                lemma=f"{verb} + {prep}",
                def_zh=f"{prep}（{case_label}）",
                quiz_type="prep",
                prompt=prompt,
                options=opts,
                answer_index=idx,
                explain=(item.get("zh") or "") + f"；支配 {case_label}",
                example_de=ex,
                example_zh=item.get("zh") or "",
                tags=["prep", case_label.lower()],
            )
        )

    # --- modal conjugations (fill-in) ---
    for mv in data["modal_verbs"]["verbs"]:
        for tense_key, tense_label in (("praesens", "Präsens"), ("praeteritum", "Präteritum")):
            forms = mv[tense_key]
            for person_key, person_label in PERSON_ORDER:
                form = forms[person_key]
                words.append(
                    make_card(
                        wid="x",
                        rank=0,
                        lemma=f"{mv['infinitiv']} · {person_label} · {tense_label}",
                        def_zh=form,
                        quiz_type="modal",
                        mode="fill",
                        prompt=f"写出变位：{mv['infinitiv']} · {person_label} · {tense_label}",
                        blanks=[{"label": tense_label, "answers": [form]}],
                        explain=f"{mv['zh']}；{data['modal_verbs']['rule_zh']}",
                        example_de=data["modal_verbs"]["rule_de"],
                        example_zh=mv["zh"],
                        tags=["modal", tense_key, person_key, "fill"],
                    )
                )

    contrasts = [
        ("dürfen", "er/es/sie", "darf", "durfte"),
        ("müssen", "ich", "muss", "musste"),
        ("können", "wir", "können", "konnten"),
        ("wollen", "ihr", "wollt", "wolltet"),
        ("sollen", "sie/Sie", "sollen", "sollten"),
    ]
    for inf, person, now, past in contrasts:
        words.append(
            make_card(
                wid="x",
                rank=0,
                lemma=f"{inf} · heute",
                def_zh=now,
                quiz_type="contrast",
                mode="fill",
                prompt=f"Heute: {inf} · {person} → ?",
                blanks=[{"label": "Präsens", "answers": [now]}],
                explain=f"Präsens = {now}；Präteritum = {past}",
                example_de=f"Gestern: {past}",
                example_zh="现在时与过去时对照",
                tags=["modal", "contrast", "fill"],
            )
        )
        words.append(
            make_card(
                wid="x",
                rank=0,
                lemma=f"{inf} · gestern",
                def_zh=past,
                quiz_type="contrast",
                mode="fill",
                prompt=f"Gestern: {inf} · {person} → ?",
                blanks=[{"label": "Präteritum", "answers": [past]}],
                explain=f"Präteritum = {past}；Präsens = {now}",
                example_de=f"Heute: {now}",
                example_zh="现在时与过去时对照",
                tags=["modal", "contrast", "fill"],
            )
        )

    return words


def main() -> None:
    data = json.loads(SRC.read_text(encoding="utf-8"))
    words = build_all(data)
    # Shuffle so study order is mixed across types (stable seed for reproducibility)
    RNG.shuffle(words)
    path = write_pack(
        pack_id="drill_verbs",
        title="刷题·动词变形与介词",
        notes="A1–B1：含义/介词=四选一；变形/情态=填空；题目乱序；无音频无配图；需 App 1.2 versionCode≥16",
        words=words,
    )
    # Also write release-friendly filename without level tag
    release_name = OUT_DIR / "DrillVerbs-1.2.deword"
    release_name.write_bytes(path.read_bytes())
    from collections import Counter

    c = Counter((w.get("quiz") or {}).get("type") for w in words)
    print(f"Wrote {len(words)} cards → {path}")
    print(f"Also → {release_name}")
    print("by type:", dict(c))
    # Sanity: adjacent ranks should not be fully sorted by type
    types = [(w.get("quiz") or {}).get("type") for w in words]
    runs = sum(1 for a, b in zip(types, types[1:]) if a == b)
    print(f"same-type adjacent pairs: {runs}/{len(types)-1} (lower ≈ more shuffled)")


if __name__ == "__main__":
    main()
