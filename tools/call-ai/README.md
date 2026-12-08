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

`parity_v3.py <model_dir> model.int8.onnx [reference.int8.onnx]` compares the int8 file with the
PyTorch weights. It reports the mean score difference and the number of windows that cross 0.5 and
0.9. If a reference int8 file is given, it also checks that the SMS `logits` output matches it.

`baseline.py`: the original SMS model on call windows, for comparison.

## Round 3 tools

* `gen_llm.py out.jsonl rounds [url] [parallel]`: dialogues from a local LLM (llama.cpp server) for
  each scenario in `llm_families.py`. `ONLY_EXTRA=1 EXTRA_SCENARIOS=hard_negatives.json` writes only
  the given scenarios.
* `llm_pipeline.py`: three stages for new synthetic calls.
  1. `gen`: Qwen3-8B writes the scenario, the dialogue, the first line where the caller asks for
     money, codes, an app or data, and an annotation (tactics, requests, summary). The output is
     JSON, constrained by a schema.
  2. `review`: Pathumma 8B scores naturalness, context and plausibility, then rewrites each line
     into spoken Thai. It answers one key per line (`1A`, `2B`, ...), so lines cannot be merged.
  3. `validate`: Python rules.
     * Schema and format: line count, first speaker, markup, Thai text, repeated lines.
     * Label consistency: a normal call never asks for OTP, a link or an app, and the scam part
       starts at the first caller line that asks.
     * Exact and near-duplicates, also against older files.
     * PII masking: phone, ID card, account, email and LINE ID.
     * `stats.json`.
     A rewrite is used only if it keeps every request where it was. Otherwise the stage-1 lines
     stay. In tests, 2 of 4 rewrites were dropped because lines collapsed or a request vanished.
* `hard_negatives.json`: normal calls that sound like scams. None of them copy a held-out family.
