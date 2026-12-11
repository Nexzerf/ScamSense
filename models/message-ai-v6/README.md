# AI message model v6: v5's message branch + call branch v4c (used by the app from v1.43)

This model joins two branches that were trained separately:

* **Message (SMS) output `logits`:** the retrained branch of
  [message-ai-v5](../message-ai-v5/README.md), unchanged. It gives the same scores as v5 (the
  Kotlin parity test checks 211 messages against the v5 reference).
* **Call output `call_logits`:** v4c, a retrain of the [v4](../message-ai-v4/README.md) recipe with
  genuine "twin" calls added. It catches many more scam calls than v3-mix.

**Licence: CC BY-SA 4.0, for education and non-commercial research only** (see v3-mix, v4 and v5
for the training data and their licences).

* **Based on:** CyberSense Thai SMS scam classifier,
  [FRAMERIA/cybersense-wangchanberta](https://huggingface.co/FRAMERIA/cybersense-wangchanberta),
  fine-tuned from **WangchanBERTa**
  ([airesearch/wangchanberta-base-att-spm-uncased](https://huggingface.co/airesearch/wangchanberta-base-att-spm-uncased),
  VISTEC-depa AI Research Institute of Thailand).
* **The file is the same shape as v2 to v5:** one ONNX file (opset 17), the same input and the same
  `vocab.tsv`. Both branches share the frozen embeddings and lower 8 layers; each has its own top 4
  layers and classifier.
* **Quantization:** int8, with the call branch's feed-forward output layers and classifier kept in
  fp32 (`qfinal.py`).
  * The check used 227 windows of 6 lines from 40 held-out calls.
  * Against the PyTorch weights, int8 differs by 0.007 on average.
  * 3 windows land on the other side of 0.9 and 1 on the other side of 0.5.
* **Joining the parts:**
  `cat model.int8.onnx.part0 model.int8.onnx.part1 model.int8.onnx.part2 model.int8.onnx.part3 > model.int8.onnx`

## Call branch v4c: training data

It uses all the training data of v4: v3-mix's sources, 494 hard negatives and 127 scam dialogues
from the three-stage pipeline (see the v4 and v3-mix READMEs). It adds genuine twins of the v4
scam scenarios:

* **Scenarios:** 13 normal-call scenarios in `tools/call-ai/hard_negatives_v5.json`, each the
  genuine version of a scam topic: a bank fee refund that needs no action, a real courier with cash
  on delivery, a police officer asking a witness to come to the station, a friend warning that
  their LINE was hacked, and so on.
* **Writing and review:** the same pipeline (`tools/call-ai/llm_pipeline.py`).
  * [Qwen3-8B](https://huggingface.co/Qwen/Qwen3-8B) (Apache-2.0) wrote 234 dialogues, run locally.
  * [Pathumma ThaiLLM 8B](https://huggingface.co/nectec/pathumma-thaillm-8b-think-3.0.0-GGUF)
    (NECTEC, Apache-2.0) reviewed them and rewrote each line into spoken Thai.
  * Python rules removed dialogues: 157 of 234 were kept. Most rejected dialogues were judged
    implausible by the reviewer: 66 of 77.
* **Speech recogniser copies:** each kept dialogue was also passed through TTS, a phone-band filter
  and the app's speech recogniser.
* **Weighting:** normal windows from the pipeline were weighted 2.0 against its scam windows (v4b,
  the same run at 1.3, was worse on dev).
* **Held-out scenarios:** none of these scenarios copy the held-out call types or the test2026 call
  types.

## Results

### Choosing the model (dev only)

Model alone, PyTorch weights, whole calls with the app's 12-line window, at 0.9:

| Dev set | v3-mix: caught | v3-mix: false alarms | v4c: caught | v4c: false alarms |
|---|---|---|---|---|
| Held-out call types, as heard (ASR) | 63/65 | 3/55 | 64/65 | **0/55** |
| Pipeline dev rounds (scam + normal) | 33/42 | 6/218 | **39/42** | 4/218 |
| ThaiScamCall dev (ASR) | 1976/1987 | 27/1883 | 1974/1987 | **19/1883** |
| AntiFakeNews test | 347/362 | 7/120 | 348/362 | **2/120** |
| Developer dev set, as heard (ASR) | 13/14 | 1/14 | 13/14 | **0/14** |
| NexVision test (messages) | 183/183 | 0/191 | 182/183 | 0/191 |
| ScamBench Thai test | 45/56 | 5/58 | 45/56 | 5/58 |

v4 and v4b were also compared; v4c had the fewest false alarms on most dev sets (on ThaiScamCall dev v4b had 16).

### test2026, measured once

The model alone (PyTorch weights, at 0.9):

| test2026 | v3-mix: caught | v3-mix: false alarms | v4c: caught | v4c: false alarms |
|---|---|---|---|---|
| Text | 66/82 | 1/151 | **80/82** | 3/151 |
| As heard (ASR) | 62/82 | 1/151 | **81/82** | 2/151 |

In the app (`LiveCallMonitor` with the int8 file and the v1.42 rules, instant hang-up at 80, AI veto
below 0.01), calls that reached each level:

| test2026 | v3-mix: caution | v3-mix: warning | v3-mix: hang-up | v6: caution | v6: warning | v6: hang-up |
|---|---|---|---|---|---|---|
| Scam, text (82) | 77 | 53 | 52 | **80** | 55 | **55** |
| Scam, ASR (82) | 74 | 40 | 35 | **81** | 42 | **40** |
| Normal, text (151) | 37 | 10 | 1 | 38 | 10 | 3 |
| Normal, ASR (151) | 32 | 8 | 1 | 33 | 8 | 3 |

* **The cost:** 2 more hang-ups on normal calls in each copy. The call AI cannot hang up by itself.
  These are rule hang-ups that v3-mix's very low score (below 0.01) turned into warnings and v4c's
  score no longer does.
* **The developer's six test scripts, the held-out call types and the developer dev set** give the
  same warnings and hang-ups with both models.

SHA-256:
```
e67804852a9b7351479d550436b00ed7ab1df80b81233f62596e1868ec94df42  model.int8.onnx (joined, 163901005 bytes)
7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384  vocab.tsv
```
