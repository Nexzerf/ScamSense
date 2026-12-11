---
license: cc-by-4.0
language:
- th
task_categories:
- text-classification
tags:
- scam-detection
- fraud
- phone-call
- thai
- synthetic
- asr
pretty_name: OnTumMai Thai Scam Call Dataset
size_categories:
- 10K<n<100K
configs:
- config_name: default
  data_files:
  - split: train
    path: data/train.jsonl
  - split: validation
    path: data/validation.jsonl
  - split: test
    path: data/test.jsonl
---

# OnTumMai Thai Scam Call Dataset (v{VERSION})

Thai phone-call transcripts labelled **scam** or **normal**, for detecting scams *while a call is
still going on*. Built for [OnTumMai](https://github.com/Nexzerf/ScamSense), an Android app that
warns older Thai people during scam calls.

ชุดข้อมูลบทสนทนาโทรศัพท์ภาษาไทย ติดป้าย "สแกม" หรือ "ปกติ" สำหรับฝึกและวัดระบบที่เตือนระหว่างสายยังคุยอยู่
บทสแกมส่วนใหญ่ระบุบรรทัดที่มิจฉาชีพเริ่มขอเงิน รหัส หรือข้อมูล เพื่อวัดได้ว่าระบบเตือนเร็วแค่ไหน

**All dialogues are synthetic or transcripts of synthetic (TTS) audio. No real person, call or
victim appears.** Names, numbers and accounts are made up.

## What is in it

{STATS_TABLE}

| Source | How it was made |
|---|---|
| `template` | Dialogues assembled from stage templates written for this project (`tools/call-ai/families.py`): {TPL_FAM} scenario families, each with opening, build-up and request stages. |
| `pathumma` | Dialogues written by [Pathumma ThaiLLM 8B](https://huggingface.co/nectec/pathumma-thaillm-8b-think-3.0.0-GGUF) (NECTEC, Apache-2.0), run locally, from this project's {LLM_FAM} scenario descriptions (`tools/call-ai/llm_families.py`). Scam scenarios follow public Thai reports (Royal Thai Police online-fraud statistics, AOC 1441, DE ministry and ThaiCERT warnings). Every scam scenario has look-alike normal calls (a real bank warning, a real police appointment, a grandchild calling from a known number). |
| `handwritten` | Subtle call-centre scripts written by hand for this project's development set. |
| `thaiscamcall_asr` | Transcripts of the audio of the [Thai Scam Call Dataset](https://huggingface.co/datasets/Paam1/ThaiScamCall) (Ingkapat J., CC BY 4.0; AI-generated TTS calls), made with the Thai Zipformer speech model the app uses (sherpa-onnx, after a 300-3400 Hz phone-line filter), so the text carries the recognition errors the app really sees. Labels come from the original file names. |

## Fields

| Field | Meaning |
|---|---|
| `id` | Stable id |
| `source` | `template`, `pathumma`, `handwritten` or `thaiscamcall_asr` |
| `family` | Scenario, e.g. `parcel_police`, `bank_fraud_alert_real` (one value, `thaiscamcall`, for the ASR part) |
| `label` | `scam` or `normal` |
| `lines` | The call, one utterance per item. For `thaiscamcall_asr`: one item per 20 s of recognised speech, with no speaker turns |
| `speakers` | `A` (caller) / `B` (callee) per line, `pathumma` only |
| `scam_start` | Index of the first line where the caller asks for money, a code, an app, a link or personal data. Absent for normal calls and where unknown |
| `text_type` | `written` or `asr` |
| `synthetic` | Always true for written dialogues; the ASR part is recognised from synthetic audio |
| `note` | Known problems with the row (see below) |
| `round` | `pathumma` generation round |
| `source_file`, `audio_seconds`, `attribution` | `thaiscamcall_asr` only |

## Splits

Splits are chosen so that a test score means something:

- **Held-out scenario families** (`sim_misuse`, `customs`, `shop_refund`, `court_debt`,
  `bank_fraud_alert_real`, `post_office`, `debt_collector_real`, `condo`) are only in `test`, for
  both `template` and `pathumma`. A model never sees these kinds of call in training.
- `pathumma` rounds where round mod 6 = 5 (5, 11, 17, …) are `validation`. Other `template` rows: about 10% `validation` by a hash of the text.
- `handwritten` is `test` only.
- `thaiscamcall_asr`: original id mod 5 = 0 → `test`, 1 → `validation`, otherwise `train`.

Rows are de-duplicated: {EXACT} exact duplicates (ignoring spaces and punctuation) and {NEAR} near-duplicate LLM
dialogues (character 4-gram Jaccard ≥ 0.8 within one family) were removed.

## Known limitations

- **Synthetic.** Real scam calls are longer, messier and more varied. Scores here overstate real-world accuracy.
- **LLM dialogues** sometimes swap caller and callee roles or put the `[!]` request marker one line
  early or late; `scam_start` is the model's own marking (or the second half of the call when it gave none).
- **{FLAGGED} `thaiscamcall_asr` rows labelled normal ask for a one-time code or a "safe account"**,
  which no genuine caller does. They keep the original label and carry a `note`; most users should drop them.
- Template dialogues reuse phrases; some carry spelling slips copied from the templates (e.g. `ไหมค่ะ`).
- The ASR part has no turn boundaries and many recognition errors (by design).
- Not reviewed by native speakers yet. `review_sample.csv` lists the rows planned for review.

## Intended use

Training and evaluating detectors that protect people from phone scams; research on early detection.
**Not** for writing scam scripts, training systems that deceive people, or judging whether a real
person committed a crime.

## Licence and attribution

CC BY 4.0. If you use the `thaiscamcall_asr` part, also credit: {TSC_CITE}.

```bibtex
@misc{ontummai_thai_scam_calls,
  title  = {OnTumMai Thai Scam Call Dataset},
  author = {OnTumMai project},
  year   = {2026},
  note   = {Version {VERSION}},
  url    = {https://github.com/Nexzerf/ScamSense}
}
```

## Rebuilding

The scripts are in `tools/call-ai/` of the OnTumMai repository: `gen.py` (templates), `gen_llm.py`
with `llm_families.py` (LLM dialogues, through a llama.cpp server), `tsc_asr.py` (transcription),
`build_dataset.py` (this release).
