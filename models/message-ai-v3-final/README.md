# AI message model v3-final: candidate trained on all data (not used by the app yet)

This model has the same recipe as the round-3 candidate [message-ai-v3](../message-ai-v3/README.md),
but it learns from **every** split: train, dev, test, and the held-out call types. It also learns
from the 410 Pathumma dialogues. The app downloads [message-ai-v3-mix](../message-ai-v3-mix/README.md) (from v1.37).

Because it has seen every test set, **no unbiased score can be reported for this model.** Use the
scores of message-ai-v3 as the estimate of how this recipe does on unseen data. Keep this file in
case the app ships a model trained on everything.

**Licence: CC BY-SA 4.0, for education and non-commercial research only** (see "Training data").

* **Based on:** CyberSense Thai SMS scam classifier,
  [FRAMERIA/cybersense-wangchanberta](https://huggingface.co/FRAMERIA/cybersense-wangchanberta),
  fine-tuned from **WangchanBERTa**
  ([airesearch/wangchanberta-base-att-spm-uncased](https://huggingface.co/airesearch/wangchanberta-base-att-spm-uncased),
  VISTEC-depa AI Research Institute of Thailand).
* **The file is the same shape as v2 and v3:**
  * One ONNX file (opset 17), with the same input and the same `vocab.tsv`.
  * `logits` is the original SMS classifier, unchanged.
  * `call_logits` is the retrained call branch: the top 4 layers and the classifier.
* **Quantization:** int8. On 457 call windows it differs from the PyTorch weights by 0.010 on
  average, and 6 windows land on the other side of 0.5. For v3 the same check gives 0.014 and 7.
* **Joining the parts:**
  `cat model.int8.onnx.part0 model.int8.onnx.part1 model.int8.onnx.part2 model.int8.onnx.part3 > model.int8.onnx`

## Training data

It uses all the data of message-ai-v3, with no split held back:

* The v2 data: template dialogues, the same dialogues as heard by the app's speech recogniser, and
  handwritten scripts.
* Thai Scam Call Dataset, Ingkapat J., https://huggingface.co/datasets/Paam1/ThaiScamCall
  (CC BY 4.0). It was transcribed with the app's Thai Zipformer after a phone-line filter.
* AntiFakeNews scam set, https://huggingface.co/datasets/Zenithgeeks/antifakenews_scam (CC BY-NC).
* Callas, https://github.com/ZenithGeeks/Callas (no licence stated).
* NexVision Lab synthetic fraud records,
  https://github.com/NexvisionLab/Automated-Investment-and-Recruitment-Fraud-Detection-Engine
  (PolyForm Noncommercial). Commercial use or production deployment needs NexVision Lab's written
  permission.
* ScamBench training set, https://huggingface.co/datasets/shaw/scambench-training (CC BY-SA 4.0).
  Only the Thai rows were used.

It also uses 410 dialogues written locally by
[Pathumma ThaiLLM 8B](https://huggingface.co/nectec/pathumma-thaillm-8b-think-3.0.0-GGUF)
(NECTEC, Apache-2.0):

* 114 come from this project's own scenarios.
* The rest come from scenarios adapted from AntiFakeNews and from
  [ICFD-31k](https://github.com/SPELLAILab/ICFD-31k) (defensive-research licence).

Because of the non-commercial and defensive-use sources, this model is for education and research
only. None of these datasets are copied into this repository; only the trained weights are here.

SHA-256:
```
8b6305399d5d1bcfeb172593030b92a46e3de9141e2384271e59902663daad27  model.int8.onnx (joined, 163901005 bytes)
7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384  vocab.tsv
```
