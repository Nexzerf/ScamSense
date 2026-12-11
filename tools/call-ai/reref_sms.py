"""Rewrites the scam probabilities in core/src/test/resources/eval/ai_model_reference.tsv for a new
int8 file (SMS output 'logits'), keeping each row's text and token ids.
usage: reref_sms.py ai_model_reference.tsv model.int8.onnx
Run it with onnxruntime 1.17.1, the version the app uses: newer versions give int8 scores up to 0.14 apart."""
import sys, numpy as np, onnxruntime as ort
path, model = sys.argv[1], sys.argv[2]
s = ort.InferenceSession(model)
out = []
for l in open(path, encoding='utf-8').read().split('\n'):
    if not l.strip():
        continue
    text, ids, _ = l.split('\t')
    x = np.array([[int(i) for i in ids.split(' ')]], dtype=np.int64)
    lo = s.run(['logits'], {'input_ids': x, 'attention_mask': np.ones_like(x)})[0][0]
    p = float(np.exp(lo[1] - lo.max()) / np.exp(lo - lo.max()).sum())
    out.append(f"{text}\t{ids}\t{p:.6f}")
open(path, 'w', encoding='utf-8').write('\n'.join(out) + '\n'); print('rows', len(out))
