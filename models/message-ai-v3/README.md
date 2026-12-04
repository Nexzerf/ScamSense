# AI message model v3: candidate (not used by the app yet)

Round-3 candidate for the call-conversation head. The app still downloads
[message-ai-v2](../message-ai-v2/README.md). The model for the app will be chosen after the last
round of training finishes. This candidate is kept here so it is not lost.

**Licence: CC BY-SA 4.0, for education and non-commercial research only** (see "Training data").

* **Based on:** CyberSense Thai SMS scam classifier,
  [FRAMERIA/cybersense-wangchanberta](https://huggingface.co/FRAMERIA/cybersense-wangchanberta),
  fine-tuned from **WangchanBERTa**
  ([airesearch/wangchanberta-base-att-spm-uncased](https://huggingface.co/airesearch/wangchanberta-base-att-spm-uncased),
  VISTEC-depa AI Research Institute of Thailand).
* **The file is the same shape as v2:** one ONNX file (opset 17), the same input, and the same
  `vocab.tsv`.
  * `logits` is the original SMS classifier, unchanged.
  * `call_logits` is the retrained call branch: the top 4 layers and the classifier. The lower 8
    layers are frozen and shared with `logits`.
* **Quantization:** int8, as in v2.
  * Measured on 457 call windows, int8 differs from the PyTorch weights by 0.014 on average.
    7 windows land on the other side of 0.5.
  * Measured the same way, v2 differs by 0.019, with 8 windows on the other side.
* **Joining the parts:**
  `cat model.int8.onnx.part0 model.int8.onnx.part1 model.int8.onnx.part2 model.int8.onnx.part3 > model.int8.onnx`

## Training data

These are the v2 data (synthetic template dialogues, the same dialogues passed through TTS and the
app's speech recogniser, and handwritten scripts), plus:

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

Because of the non-commercial sources, this model is for education and research only. None of
these datasets are copied into this repository; only the trained weights are here.

## Results

The scores below count whole calls, scored line by line with the app's 12-line window, at threshold 0.5.
The PyTorch weights were used. None of these test or dev splits were used in training.

| Set | v2: scams caught | v2: false alarms | v3 candidate: scams caught | v3 candidate: false alarms |
|---|---|---|---|---|
| ThaiScamCall dev (ASR) | 1806/1987 | 440/1883 (23%) | 1977/1987 | 37/1883 (2.0%) |
| AntiFakeNews test | 357/362 | 48/120 (40%) | 353/362 | 9/120 (7.5%) |
| Callas test | 57/57 | 6/15 | 57/57 | 0/15 |
| NexVision test (messages) | 180/183 | 133/191 | 183/183 | 0/191 |
| ScamBench Thai test | 44/56 | 19/58 | 48/56 | 8/58 |
| Held-out call types, as heard (ASR) | 64/65 | 6/55 | 64/65 | 8/55 |
| Developer dev set, as heard (ASR) | 12/14 | 0/14 | 13/14 | 1/14 |

SHA-256:
```
24b29f6429771ec0f3971974aa7dbc211d76085848aef4839ef0ac651ae873a2  model.int8.onnx (joined, 163901005 bytes)
7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384  vocab.tsv
```
