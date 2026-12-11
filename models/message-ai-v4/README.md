# AI message model v4: more scam calls (candidate, not used by the app yet)

This model uses the recipe of [message-ai-v3-mix](../message-ai-v3-mix/README.md), the model the app
uses from v1.37. It adds **new scam calls** written by the same three-stage pipeline that wrote the
hard negatives. v3-mix had added only normal calls.

The aim is to catch more scam scripts of kinds the model has never seen. The new scenarios include
a bank QR refund, remote "account protection", a parcel overcharge OTP and a warrant with bail over
LINE.

**Licence: CC BY-SA 4.0, for education and non-commercial research only** (see "Training data").

* **Based on:** CyberSense Thai SMS scam classifier,
  [FRAMERIA/cybersense-wangchanberta](https://huggingface.co/FRAMERIA/cybersense-wangchanberta),
  fine-tuned from **WangchanBERTa**
  ([airesearch/wangchanberta-base-att-spm-uncased](https://huggingface.co/airesearch/wangchanberta-base-att-spm-uncased),
  VISTEC-depa AI Research Institute of Thailand).
* **The file is the same shape as v2, v3 and v3-mix:**
  * One ONNX file (opset 17), with the same input and the same `vocab.tsv`.
  * `logits` is the original SMS classifier, unchanged. Its output matches v3-mix exactly.
  * `call_logits` is the retrained call branch: the top 4 layers and the classifier. The lower 8
    layers are frozen and shared with `logits`.
* **Quantization:** int8, with the call branch's feed-forward output layers and classifier kept in
  fp32 (`qfinal.py`).
  * The check used 227 windows of 6 lines from 40 held-out calls.
  * Against the PyTorch weights, int8 differs by 0.008 on average.
  * 4 windows land on the other side of 0.9 and none on the other side of 0.5.
* **Joining the parts:**
  `cat model.int8.onnx.part0 model.int8.onnx.part1 model.int8.onnx.part2 model.int8.onnx.part3 > model.int8.onnx`

## Training data

It uses all the training data of message-ai-v3-mix (see its README for the sources and their
licences), and adds scam calls.

* **Scenarios:** 16 scam scenarios from `tools/call-ai/scam_scenarios_v4.json`.
* **Writing and review:** the same pipeline as the hard negatives (`tools/call-ai/llm_pipeline.py`).
  * [Qwen3-8B](https://huggingface.co/Qwen/Qwen3-8B) (Apache-2.0) wrote the dialogues, run locally.
  * [Pathumma ThaiLLM 8B](https://huggingface.co/nectec/pathumma-thaillm-8b-think-3.0.0-GGUF)
    (NECTEC, Apache-2.0) scored them and rewrote each line into spoken Thai.
  * Python rules removed dialogues. The rules are the same as for the hard negatives.
* **Kept:** 127 scam dialogues.
* **Speech recogniser copies:** each kept dialogue was also passed through TTS, a phone-band filter
  and the app's speech recogniser.
* **Sampling:** training takes every scam window from these dialogues (2,527) and 3,900 windows of
  hard negatives.
* **Held-out scenarios:** none of these scenarios copy the held-out call types or the test2026 call
  types.

Because of the non-commercial sources, this model is for education and research only. None of
these datasets are copied into this repository; only the trained weights are here.

## Test set: test2026

test2026 is a new held-out set made for this round: 233 calls from
`tools/call-ai/test2026_scenarios.json`.

* **Content:** 82 scam calls and 151 normal calls. Most normal calls are the genuine version of a
  scam topic, such as a real lottery prize, a real wrong transfer or a real call-up notice.
* **Source:** written by the same pipeline, with a clean copy and a speech-recogniser copy.
* **Use:** it was never used for training or for choosing settings.

## Results

### The AI model alone

* **Scoring:** whole calls, scored line by line with the app's 12-line window, at 0.9.
* **Weights:** the PyTorch weights were used.

| Set | v3-mix: caught | v3-mix: false alarms | v4: caught | v4: false alarms |
|---|---|---|---|---|
| test2026, text | 66/82 (80.5%) | 1/151 (0.7%) | 79/82 (96.3%) | 5/151 (3.3%) |
| test2026, as heard (ASR) | 62/82 (75.6%) | 1/151 (0.7%) | 80/82 (97.6%) | 9/151 (6.0%) |
| ThaiScamCall dev (ASR) | 1976/1987 | 27/1883 (1.4%) | 1967/1987 | 19/1883 (1.0%) |
| AntiFakeNews test | 347/362 | 7/120 | 343/362 | 4/120 |
| Callas test | 57/57 | 0/15 | 56/57 | 0/15 |
| NexVision test (messages) | 183/183 | 0/191 | 183/183 | 0/191 |
| ScamBench Thai test | 45/56 | 5/58 | 44/56 | 6/58 |
| Held-out call types, as heard (ASR) | 63/65 | 3/55 | 63/65 | 3/55 |
| Developer dev set, as heard (ASR) | 13/14 | 1/14 | 14/14 | 0/14 |
| Recorded real scam calls | 3/3 | – | 3/3 | – |

* **Where v4's false alarms on test2026 fall:** the genuine calls about a scam topic.
  * A real lottery prize: 1 text call, 3 ASR calls.
  * A real wrong transfer: 1 text call, 2 ASR calls.
  * A real call-up notice, a real charity receipt and a real debt clinic: 1 call each.
* **Where v3-mix's misses fall:** v4 catches most of these, although none of its new scenarios is
  about these topics:
  * money sent by mistake;
  * the digital lottery;
  * the government wallet;
  * the funeral fund;
  * flood charity.

### In the app (rules + AI)

* **Pipeline:** `LiveCallMonitor` with the int8 file, as in the app.
* **What the AI can do:** the call AI can only raise a call to "caution". A warning or a hang-up
  still needs the rules.
* **Calls counted:** calls that reached each level, with the instant hang-up at score 80 as in the
  app.

| test2026 | v3-mix: caution | v3-mix: warning | v3-mix: hang-up | v4: caution | v4: warning | v4: hang-up |
|---|---|---|---|---|---|---|
| Scam, text (82) | 77 | 53 | 53 | 80 | 55 | 55 |
| Scam, ASR (82) | 74 | 40 | 36 | 81 | 42 | 39 |
| Normal, text (151) | 37 | 10 | 10 | 41 | 10 | 10 |
| Normal, ASR (151) | 32 | 8 | 7 | 37 | 8 | 7 |

* **Hang-ups on normal calls:** the same with both models. They come from the rules.
* **Other sets:** the held-out call types, the developer dev set and the developer's six test
  scripts give the same warnings and hang-ups with both models.

SHA-256:
```
ec987865d6b9f759727d8f44c9385ba3d52a6a92de5db1e78b56f475c6fe5849  model.int8.onnx (joined, 163901005 bytes)
7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384  vocab.tsv
```

## Follow-up: v4b and v4c (not used)

Two more runs added "twin" normal calls (the genuine version of each v4 scam scenario,
`tools/call-ai/hard_negatives_v5.json`) and weighted them 1.3 (v4b) and 2.0 (v4c).

* **Dev (model alone, 0.9):** v4c was the best of v3-mix, v4, v4b and v4c. Held-out call types as
  heard: 64/65 caught, 0/55 false alarms (v3-mix 63/65, 3/55). AntiFakeNews: 2/120 false alarms
  (v3-mix 7/120).
* **test2026, measured once:** the model alone catches 80/82 (text) and 81/82 (ASR) scams, with
  3/151 and 2/151 false alarms (v3-mix: 66/82 and 62/82, with 1/151 and 1/151).
* **In the app (rules + AI):** hang-ups on scam calls rise from 52 to 55 (text) and 35 to 40 (ASR),
  but hang-ups on normal calls rise from 1 to 3 in both. The app's AI veto (score below 0.01) no
  longer cancels two rule hang-ups.

The aim was no more false hang-ups than v3-mix, so v1.42 kept v3-mix's call branch (in v5). The
user then chose v4c for its catch rate, accepting the two extra hang-ups:
[message-ai-v6](../message-ai-v6/README.md) is used from v1.43.
