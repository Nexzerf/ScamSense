# AI message model v3-mix: with hard negatives (used by the app v1.37–v1.41; its call branch is kept in [v5](../message-ai-v5/README.md))

This model uses the recipe of the round-3 candidate [message-ai-v3](../message-ai-v3/README.md)
and adds **normal calls that sound like scams** (hard negatives). Examples are a bank saying a new
card is ready, a hospital confirming an appointment, or the electricity office calling about a meter.
From v1.37 OnTumMai's optional "ตรวจข้อความด้วย AI" (Settings) downloads this model instead of
[message-ai-v2](../message-ai-v2/README.md).

The aim is fewer false alarms on these calls while catching as many scams as message-ai-v3.

**Licence: CC BY-SA 4.0, for education and non-commercial research only** (see "Training data").

* **Based on:** CyberSense Thai SMS scam classifier,
  [FRAMERIA/cybersense-wangchanberta](https://huggingface.co/FRAMERIA/cybersense-wangchanberta),
  fine-tuned from **WangchanBERTa**
  ([airesearch/wangchanberta-base-att-spm-uncased](https://huggingface.co/airesearch/wangchanberta-base-att-spm-uncased),
  VISTEC-depa AI Research Institute of Thailand).
* **The file is the same shape as v2 and v3:**
  * One ONNX file (opset 17), with the same input and the same `vocab.tsv`.
  * `logits` is the original SMS classifier, unchanged. It gives the same output as v3.
  * `call_logits` is the retrained call branch: the top 4 layers and the classifier. The lower 8
    layers are frozen and shared with `logits`.
* **Quantization:** int8, with the call branch's feed-forward output layers and classifier kept in
  fp32 (`qfinal.py`).
  * The check used 227 windows of 6 lines from 40 held-out calls.
  * Against the PyTorch weights, int8 differs by 0.011 on average.
  * 1 window lands on the other side of 0.9, the app's threshold, and 6 on the other side of 0.5.
  * For v3, the same check gives 0.011, 4 windows at 0.9 and 1 at 0.5.
* **Joining the parts:**
  `cat model.int8.onnx.part0 model.int8.onnx.part1 model.int8.onnx.part2 model.int8.onnx.part3 > model.int8.onnx`

## Training data

It uses the training splits of message-ai-v3. These are:

* The v2 data: template dialogues, the same dialogues as heard by the app's speech recogniser, and
  handwritten scripts.
* Thai Scam Call Dataset, Ingkapat J., https://huggingface.co/datasets/Paam1/ThaiScamCall
  (CC BY 4.0). It was transcribed with the app's Thai Zipformer after a phone-line filter.
* AntiFakeNews scam set, https://huggingface.co/datasets/Zenithgeeks/antifakenews_scam (CC BY-NC).
* Callas, https://github.com/ZenithGeeks/Callas (no licence stated).
* NexVision Lab synthetic fraud records,
  https://github.com/NexvisionLab/Automated-Investment-and-Recruitment-Fraud-Detection-Engine
  (PolyForm Noncommercial). The records are synthetic.
  * Commercial use or production deployment needs NexVision Lab's written permission.
* ScamBench training set, https://huggingface.co/datasets/shaw/scambench-training (CC BY-SA 4.0).
  Only the Thai rows were used.

It adds hard negatives: normal calls only, and no scam calls.

* **Scenarios:** 37 normal-call scenarios from `tools/call-ai/hard_negatives.json`, with 20 rounds
  each, giving 740 dialogues.
* **Writing:** [Qwen3-8B](https://huggingface.co/Qwen/Qwen3-8B) (Apache-2.0) wrote the dialogues,
  run locally.
* **Review:** [Pathumma ThaiLLM 8B](https://huggingface.co/nectec/pathumma-thaillm-8b-think-3.0.0-GGUF)
  (NECTEC, Apache-2.0) scored them and rewrote each line into spoken Thai.
* **Filtering:** Python rules removed dialogues (`tools/call-ai/llm_pipeline.py`).
  * 494 of 740 passed.
  * Most rejected dialogues were judged implausible by the reviewer: 217 of 246.
* **Speech recogniser copies:** each passing dialogue was also passed through TTS, a phone-band
  filter and the app's speech recogniser.
* **Sampling:** training samples 3,900 windows from the training rounds. The earlier hn4 trial used
  10,400; with that many it missed more scams.
* **Held-out scenarios:** none of these scenarios copy the held-out call types.

Because of the non-commercial sources, this model is for education and research only. None of
these datasets are copied into this repository; only the trained weights are here.

## Results

* **Scoring:** whole calls, scored line by line with the app's 12-line window, at the app's
  threshold of 0.9.
* **Weights:** the PyTorch weights were used.
* **Splits:** none of the test or dev splits were used in training.
* **Hard negatives (dev):** these are the dev rounds of the same 37 scenarios that training used.
  This favours v3-mix, so its number there is likely better than it would be on new calls.

| Set | v2: caught | v2: false alarms | v3: caught | v3: false alarms | v3-mix: caught | v3-mix: false alarms |
|---|---|---|---|---|---|---|
| ThaiScamCall dev (ASR) | 1771/1987 | 324/1883 (17%) | 1972/1987 | 19/1883 (1.0%) | 1976/1987 | 27/1883 (1.4%) |
| AntiFakeNews test | 354/362 | 41/120 (34%) | 348/362 | 6/120 | 347/362 | 7/120 |
| Callas test | 56/57 | 5/15 | 57/57 | 0/15 | 57/57 | 0/15 |
| NexVision test (messages) | 180/183 | 106/191 | 183/183 | 0/191 | 183/183 | 0/191 |
| ScamBench Thai test | 43/56 | 16/58 | 45/56 | 6/58 | 45/56 | 5/58 |
| Held-out call types, as heard (ASR) | 63/65 | 5/55 | 64/65 | 4/55 | 63/65 | 3/55 |
| Developer dev set, as heard (ASR) | 12/14 | 0/14 | 12/14 | 1/14 | 13/14 | 1/14 |
| Hard negatives dev (152 normal calls) | not measured | not measured | – | 21/152 (13.8%) | – | 5/152 (3.3%) |
| Recorded real scam calls | 3/3 | – | 3/3 | – | 3/3 | – |

Differences of one to three calls are about as large as retraining with another random seed makes.

SHA-256:
```
dbd5a3718e6f849b25ba2aafb66b0344bce9d940eb9f817052aa116482602a9f  model.int8.onnx (joined, 163901005 bytes)
7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384  vocab.tsv
```
