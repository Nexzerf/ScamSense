# AI message model v5: retrained message branch (used by the app in v1.42; its message branch is kept in [v6](../message-ai-v6/README.md))

This model keeps the call branch of [message-ai-v3-mix](../message-ai-v3-mix/README.md) unchanged
and retrains the **message (SMS) branch** for the first time. Until v5 the SMS output was the
original CyberSense classifier.

The aim is to catch more scam SMS and to raise fewer alarms on genuine notices, without more false
alarms on normal messages.

**Licence: CC BY-SA 4.0, for education and non-commercial research only** (see "Training data").

* **Based on:** CyberSense Thai SMS scam classifier,
  [FRAMERIA/cybersense-wangchanberta](https://huggingface.co/FRAMERIA/cybersense-wangchanberta),
  fine-tuned from **WangchanBERTa**
  ([airesearch/wangchanberta-base-att-spm-uncased](https://huggingface.co/airesearch/wangchanberta-base-att-spm-uncased),
  VISTEC-depa AI Research Institute of Thailand).
* **The file is the same shape as v2, v3, v3-mix and v4:**
  * One ONNX file (opset 17), with the same input and the same `vocab.tsv`.
  * `logits` is the retrained SMS classifier: the top 4 layers and the classifier. The lower 8
    layers (and the embeddings) are frozen, so they are still shared with the call branch.
  * `call_logits` is the call branch of v3-mix. Its output matches v3-mix exactly (the Kotlin
    parity test checks 43 windows against the v3-mix reference).
* **Calibration:** the SMS classifier's scam bias was lowered by 2 logits after training, so the
  app's threshold (0.30) gives about the same false alarms on genuine SMS as before. The shift was
  chosen on dev data with the int8 file.
* **Quantization:** int8, as v3-mix (`qfinal.py`).
* **Joining the parts:**
  `cat model.int8.onnx.part0 model.int8.onnx.part1 model.int8.onnx.part2 model.int8.onnx.part3 > model.int8.onnx`

## Training data

The SMS branch was trained with `tools/call-ai/train_sms.py` (2 epochs, learning rate 2e-5,
2,421 messages):

* **A screening dataset from members of the OnTumMai project** (a CSV of Thai scam and normal
  messages). Its rows are near-copies of a few hundred core messages, so the CSV was first reduced
  to 176 core messages and split by core: 123 for training, 26 for dev and 27 for test. Training
  repeats each training core 4 times. The CSV is not published and is not in this repository.
* NexVision Lab synthetic fraud records,
  https://github.com/NexvisionLab/Automated-Investment-and-Recruitment-Fraud-Detection-Engine
  (PolyForm Noncommercial): 1,500 records of the training split.
  * Commercial use or production deployment needs NexVision Lab's written permission.
* ScamBench training set, https://huggingface.co/datasets/shaw/scambench-training (CC BY-SA 4.0):
  800 Thai rows outside its test split.

Not used for training or for choosing settings:

* the real Thai SMS set (Rangsit): its dev half chose the training run and the calibration, its
  test half was measured once;
* the CSV's dev and test cores (the dev cores helped choose the training run);
* screenshots of real messages sent by members of the project, measured once (not published);
* `thai_scam_benchmark.tsv`, kept as a guard.

Because of the non-commercial sources, this model is for education and research only. None of
these datasets are copied into this repository; only the trained weights are here.

## Results (in the app: rules + AI)

* **Pipeline:** `ScamAnalyzer` with the int8 file, as in the app (`RealSmsEvaluation`).
* **Flagged:** "suspicious" or "dangerous". The rules are those of v1.42 in both columns.

| Set | v3-mix: flagged | v3-mix: dangerous | v5: flagged | v5: dangerous |
|---|---|---|---|---|
| Real SMS dev, scam (224) | 183 | 107 | **191** | 110 |
| Real SMS dev, normal (174) | 23 | 3 | 22 | 3 |
| Real SMS dev, OTP (174) | 13 | 0 | 13 | 0 |
| CSV dev, scam (16) | 16 | 13 | 16 | 13 |
| CSV dev, normal (10) | 1 | 0 | 0 | 0 |
| Benchmark guard, scam (60) | 59 | 47 | 59 | 46 |
| Benchmark guard, normal (60) | 7 | 0 | 5 | 0 |

Test, measured once after the choice was made:

| Set | v3-mix: flagged | v3-mix: dangerous | v5: flagged | v5: dangerous |
|---|---|---|---|---|
| Real SMS test, scam (235) | 173 | 65 | **189** | 68 |
| Real SMS test, normal (193) | 27 | 6 | 26 | 6 |
| Real SMS test, OTP (165) | 9 | 0 | 8 | 0 |
| CSV test, scam (17) | 17 | 10 | 16 | 9 |
| CSV test, normal (10) | 1 | 0 | 1 | 0 |
| Screenshots, scam (53) | 51 | 31 | 52 | 31 |
| Screenshots, normal and ads (5) | 0 | 0 | 0 | 0 |

* **Advertising SMS** are flagged a little more often (dev 70 → 76 of 134, test 116 → 123 of 176),
  almost all as "suspicious".
* **Two CSV test messages got weaker:** a "send the money back to this other account" wrong-transfer
  message went from suspicious to safe, and "Mum, this is my new number" went from dangerous to
  suspicious. They were not used to change anything.
* **Calls:** the call output is unchanged, so live-call warnings and hang-ups are the same as with
  v3-mix. v6 replaces it.

SHA-256:
```
919cd049b82d1eadf5886e9b09881880c3196df6616acfe6898f127a9813144f  model.int8.onnx (joined, 163901005 bytes)
7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384  vocab.tsv
```
