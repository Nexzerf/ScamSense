# AI message model v7: retrained message branch + call branch v4c (used by the app from v1.47)

This model keeps the call branch of [message-ai-v6](../message-ai-v6/README.md) (v4c) and retrains the
**message (SMS) branch** with more data. From v1.47 the app also lets a very sure "ordinary message"
score keep weak rule signals from becoming a warning (see "In the app").

**Licence: CC BY-SA 4.0, for education and non-commercial research only** (see "Training data").

* **Based on:** CyberSense Thai SMS scam classifier,
  [FRAMERIA/cybersense-wangchanberta](https://huggingface.co/FRAMERIA/cybersense-wangchanberta),
  fine-tuned from **WangchanBERTa**
  ([airesearch/wangchanberta-base-att-spm-uncased](https://huggingface.co/airesearch/wangchanberta-base-att-spm-uncased),
  VISTEC-depa AI Research Institute of Thailand).
* **The file has the same inputs and outputs as v2 to v6:** one ONNX file (opset 17), the same input
  and the same `vocab.tsv`. Both branches share the frozen embeddings and lower 8 layers; each has its
  own top 4 layers and classifier.
  * `logits`: the retrained SMS classifier. Its scam bias was lowered by 4 logits after training, chosen
    on the dev half of the real-SMS set so that genuine SMS and OTPs are not flagged more often.
  * `call_logits`: the call branch of v6, unchanged in training.
* **Quantization:** int8 (`qfinal.py`, `SMS_FP32=1`), except the layers that int8 moved too much:
  * Kept out of int8: the SMS head, the output dense layers (attention and feed-forward) of the SMS
    branch's top 4 layers, and, as in v6, the call head and the call branch's feed-forward output layers.
    In int8 the new SMS layers moved scores by up to 0.9 on real SMS.
  * Those weights are stored as **fp16** (`fp16w.py`) and cast back to fp32 when the model loads, so the
    file is 157 MB instead of 199 MB.
  * **SMS head, 897 dev-half real SMS:** the file differs from the PyTorch weights by 0.019 on average.
    10 messages land on the other side of 0.30, the app's threshold. The 199 MB fp32 version gives
    0.019 and 9.
  * **Call head, 227 windows of 6 lines from 40 held-out calls:** 0.007 on average. 3 windows land on
    the other side of 0.9 and 1 on the other side of 0.5, as in v6.
* **Joining the parts:**
  `cat model.int8.onnx.part0 model.int8.onnx.part1 model.int8.onnx.part2 model.int8.onnx.part3 > model.int8.onnx`

## Training data (SMS branch)

`tools/call-ai/train_sms.py`: 2 epochs, learning rate 2e-5, top 4 layers, 7,978 messages. It has the v5
data plus three new sources:

* **From v5:**
  * The screening CSV from members of the OnTumMai project: 123 training cores, each repeated 4 times.
    It is not published.
  * NexVision Lab synthetic fraud records (PolyForm Noncommercial): 1,500.
  * ScamBench, Thai rows outside its test split (CC BY-SA 4.0): 429.
* **New:**
  * **Thai-True-Fake-News**, https://huggingface.co/datasets/EXt1/Thai-True-Fake-News (headlines from the
    Anti-Fake News Center Thailand; the card states no licence):
    * Fake headlines about money (loans, jobs, investments, links, accounts, prizes): scam.
    * True headlines: not scam.
    * 3,418 for training.
  * **AntiFakeNews scam set**, https://huggingface.co/datasets/Zenithgeeks/antifakenews_scam (CC BY-NC):
    one window of 2 or 3 lines from each training call. 2,000 for training.
  * **Thai Call Center Call Log**, https://www.kaggle.com/datasets/jxxn03x/thai-call-center-call-log-dataset
    (its licence could not be checked):
    * Scam: scam.
    * General, Official and Verification-call: not scam.
    * Dropped: Unknow rows, and Official rows that ask for a key press, a link or data, whose labels look wrong.
    * 139 for training.

Each new source kept 20–30% of its rows as a dev split. None of the test sets below were used in training.

Because of the non-commercial and unlicensed sources, this model is for education and research only. None
of these datasets are copied into this repository; only the trained weights are here.

### Tried and not used

* **All 12 layers trained:** dev results were the same as with the top 4.
* **One model for both tasks:** one encoder trained on SMS and calls with two heads (`train_joint.py`).
  * The file is 107 MB.
  * Its call head was worse on dev. Held-out call types as heard: 61/65 caught, 3/55 false alarms
    (v4c: 64/65, 0/55).
  * Its SMS head raised more false alarms.
* **1,387 synthetic SMS:** written by Qwen3-8B, reviewed by Pathumma 8B, filtered by Python
  (`sms_pipeline.py`, 73 scenarios). On dev they added 1 caught scam and 4 false alarms.
* **PhishDestroy domain blocklist:** none of the 361 links in real scam SMS were on it.

## In the app (rules + AI)

* **Pipeline:** `ScamAnalyzer` with the int8 file, as in the app (`RealSmsEvaluation`).
* **Rules:** those of v1.47.
* **The new veto:** an SMS score below 0.003 (`AI_SMS_VETO`) caps a rule score short of "dangerous"
  below "suspicious". Chosen on dev.
* **Flagged:** "suspicious" or "dangerous".

Dev (chosen on):

| Set | v6, no veto: flagged | v6: dangerous | v7 + veto: flagged | v7 + veto: dangerous |
|---|---|---|---|---|
| Real SMS dev, scam (224) | 191 | 132 | **210** | 138 |
| Real SMS dev, normal (174) | 22 | 3 | 21 | 4 |
| Real SMS dev, OTP (174) | 13 | 0 | **1** | 0 |
| CSV dev, scam (16) | 16 | 16 | 16 | 15 |
| CSV dev, normal (10) | 0 | 0 | 0 | 0 |

Test, measured once after the choice was made:

| Set | v6, no veto: flagged | v6: dangerous | v7 + veto: flagged | v7 + veto: dangerous |
|---|---|---|---|---|
| Real SMS test, scam (235) | 189 | 97 | **214** | 101 |
| Real SMS test, normal (193) | 26 | 6 | **23** | 7 |
| Real SMS test, OTP (165) | 8 | 0 | **5** | 0 |
| CSV test, scam (17) | 16 | 11 | **17** | 13 |
| CSV test, normal (10) | 1 | 0 | **0** | 0 |
| Screenshots, scam (53) | 52 | 37 | **53** | 41 |
| Benchmark guard, scam (60) | 59 | 48 | 58 | 45 |
| Benchmark guard, normal (60) | 5 | 0 | **2** | 0 |

**Calls:** the call branch is v6's. Live-call warnings and hang-ups are those of v6.

SHA-256:
```
407f159fffb3f74ad6a4709636c20172313b503e93d63b3407a7384197124178  model.int8.onnx (joined, 156783585 bytes)
7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384  vocab.tsv
```
