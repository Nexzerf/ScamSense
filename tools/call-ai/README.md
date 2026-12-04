# Call-conversation AI: data, training, export

How `models/message-ai-v2` (output `call_logits`) was built. Python 3.11+; torch, transformers,
tokenizers, onnx, onnxruntime (1.17.1 to check what the app runs), sherpa-onnx for `asr.py`.
Set `CALL_AI_WORK` to a folder with `clf/models/FRAMERIA_cybersense-wangchanberta` (from Hugging
Face), and for `asr.py` also `sherpa/model/sherpa-onnx-zipformer-thai-2024-06-20` and
`sherpa/tts/vits-mms-tha`. Run the scripts from the working folder.

1. `families.py`: call scripts by family. Each stage is a list of alternative lines. A stage is
   tagged `s` when it asks for an action a scammer needs: OTP, transfer, installing an app,
   secrecy, accusing you of a crime. Topic-only lines ("this is the bank") are `n`. Normal
   families include look-alikes: real bank fraud alerts, police case updates, debt collectors,
   insurance claims, and so on.
2. `gen.py corpus.json`: random dialogues. `train` never uses the held-out families
   (scam: sim_misuse, customs, shop_refund, court_debt; normal: bank_fraud_alert_real,
   post_office, debt_collector_real, condo). `heldout` uses only those.
   `heldout_sub.json` (120 calls) and `train_sub.json` (400 calls) were sampled with `random.Random(5)`.
3. `asr.py in.json out.json`: each line through TTS, a 300-3400 Hz phone band (sometimes with
   noise) and the app's Zipformer recognizer. Adds the `asr` field.
4. `train.py m_f8b '{"epochs": 2, "freeze": 8, "extra": ["train_asr.json"]}'`: windows of
   3/4/6/8/12 lines. A window is a scam only if it holds an `s` line. Lower 8 layers frozen.
5. `evalcalls.py m_f8b`: whole calls, line by line, at several thresholds.
6. `export_dual.py m_f8b <out> 8`: one ONNX with `logits` (original SMS model) and `call_logits`.
   Then `qfinal.py <out>/pre.onnx model.int8.onnx` for the shipped quantization.
7. `reref.py core/src/test/resources/eval/call_ai_reference.tsv model.int8.onnx`: reference
   scores for the Kotlin parity test (`AiModelParityTest`, run with `-PaiModel=<dir>`).

`baseline.py`: the original SMS model on call windows, for comparison.
