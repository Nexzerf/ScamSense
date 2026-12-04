# AI message model v1 (CC BY-SA 4.0)

Downloaded by OnTumMai's optional "ตรวจข้อความด้วย AI" (Settings). Not part of the app's code
licence: these files are under **CC BY-SA 4.0** (https://creativecommons.org/licenses/by-sa/4.0/).

* **Model:** CyberSense Thai SMS scam classifier,
  [FRAMERIA/cybersense-wangchanberta](https://huggingface.co/FRAMERIA/cybersense-wangchanberta),
  fine-tuned from **WangchanBERTa**
  ([airesearch/wangchanberta-base-att-spm-uncased](https://huggingface.co/airesearch/wangchanberta-base-att-spm-uncased),
  VISTEC-depa AI Research Institute of Thailand).
* **Changes by OnTumMai:** converted to ONNX (opset 17) with per-channel int8 weights (dynamic
  quantization); the vocabulary exported as `vocab.tsv` (piece, score; one line per id).
  These modified files are shared under the same licence.
* `model.int8.onnx` is split into three parts (GitHub file-size limits); join them in order:
  `cat model.int8.onnx.part0 model.int8.onnx.part1 model.int8.onnx.part2 > model.int8.onnx`

The original model card calls it a demo trained on 700 messages. Results on real Thai SMS:
[docs/evaluation/REAL_SMS.md](../../docs/evaluation/REAL_SMS.md).

SHA-256:
```
3cdad7c3f5f58e3c4f9c4cb39caca459cd4ec2c34a15df6ec858af66afe09073  model.int8.onnx (joined)
7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384  vocab.tsv
```
