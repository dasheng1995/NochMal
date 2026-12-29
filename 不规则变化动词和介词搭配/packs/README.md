# 刷题词包 · 动词变形与介词

## 产物

| 文件 | 说明 |
|------|------|
| `drill_verbs.deword` / `DrillVerbs-1.2.deword` | 含义/介词四选一 + 变形/情态填空（A1–B1，乱序） |
| 需 App | **1.2**（`versionCode` ≥ 16） |

重新生成：

```powershell
$env:PYTHONIOENCODING='utf-8'
python ..\build_drill_packs.py
```

## 词条 `quiz` 字段（App 1.3+）

```json
"quiz": {
  "type": "meaning|forms|prep|modal|contrast",
  "mode": "choice|fill",
  "prompt": "题干（刷题页主文案）",
  "options": ["正确项", "干扰1", "干扰2", "干扰3"],
  "answer_index": 0,
  "blanks": [
    {"label": "Präteritum", "answers": ["fiel aus"]},
    {"label": "Partizip II", "answers": ["ausgefallen"]}
  ],
  "explain": "答对后详情页补充说明"
}
```

- `mode=choice`：嵌入四选一（含义 / 介词）。
- `mode=fill`：变形 / 情态变位填空；判分忽略大小写与多余空格。
- 无配图 / 无音频：刷题页自动隐藏配图区和发音按钮。
- 旧词包（无 `quiz`）行为不变。
