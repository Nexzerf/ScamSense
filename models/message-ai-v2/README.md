# AI message model v2 (CC BY-SA 4.0)

Downloaded by OnTumMai's optional "ตรวจข้อความด้วย AI" (Settings) up to v1.36. From v1.37 the app
downloads [message-ai-v3-mix](../message-ai-v3-mix/README.md); phones that have v2 keep using it until they
update. Not part of the app's code
licence: these files are under **CC BY-SA 4.0** (https://creativecommons.org/licenses/by-sa/4.0/).

* **Based on:** CyberSense Thai SMS scam classifier,
  [FRAMERIA/cybersense-wangchanberta](https://huggingface.co/FRAMERIA/cybersense-wangchanberta),
  fine-tuned from **WangchanBERTa**
  ([airesearch/wangchanberta-base-att-spm-uncased](https://huggingface.co/airesearch/wangchanberta-base-att-spm-uncased),
  VISTEC-depa AI Research Institute of Thailand).
* **Changes by OnTumMai** (shared under the same licence):
  * One ONNX file (opset 17) with two outputs:
    * `logits`: the original SMS classifier, unchanged. Same scores as
      [message-ai-v1](../message-ai-v1/README.md).
    * `call_logits`: a second copy of the top 4 transformer layers and the classifier, fine-tuned
      on rolling windows of synthetic Thai phone-call transcripts (scam and normal), shown as
      written and as heard through text-to-speech, a phone line and the app's speech recognizer.
      The embeddings and lower 8 layers are frozen and shared by both outputs.
  * Weights are int8 (per-channel dynamic quantization). The call branch's feed-forward output
    layers and classifier stay fp32: in int8 they moved call scores by 0.11 on average.
  * The vocabulary is exported as `vocab.tsv` (piece, score; one line per id).
* **Input** for both outputs: `<s>` + `Sender: SMS | ` + text + `</s>`, at most 128 tokens. For
  `call_logits` a longer window keeps the start (`<s>` and the prefix) and the newest tokens.
* `model.int8.onnx` is split into four parts (GitHub file-size limits). Join them in order:
  `cat model.int8.onnx.part0 model.int8.onnx.part1 model.int8.onnx.part2 model.int8.onnx.part3 > model.int8.onnx`
* Training and export scripts: [tools/call-ai](../../tools/call-ai/README.md). Results:
  [docs/LIVE_CALL.md](../../docs/LIVE_CALL.md#ai-conversation-model).

The training calls are synthetic: written by the developers, not recorded from real calls.

SHA-256:
```
312852dc08b2ec58437df27ee5b4017b309f491dab98820aabec2b2996073946  model.int8.onnx (joined, 163901005 bytes)
7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384  vocab.tsv
```
