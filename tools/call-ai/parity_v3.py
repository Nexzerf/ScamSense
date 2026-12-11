"""int8 ONNX call_logits vs the PyTorch model on 6-line windows of the first 40 held-out calls (as cmpq.py);
also checks the SMS 'logits' output against a reference int8 file."""
import sys, json, numpy as np, torch, onnxruntime as ort
from train import encode
from transformers import AutoModelForSequenceClassification
m = AutoModelForSequenceClassification.from_pretrained(sys.argv[1]).eval(); s = ort.InferenceSession(sys.argv[2])
ref = ort.InferenceSession(sys.argv[3]) if len(sys.argv) > 3 else None
calls = json.load(open('heldout_sub.json', encoding='utf-8'))
d, n, n9, sd = [], 0, 0, []
for c in calls[:40]:
    L = c['lines']
    for i in range(len(L)):
        ids = encode(' '.join(L[max(0, i - 5):i + 1])); feed = {'input_ids': np.array([ids], dtype=np.int64), 'attention_mask': np.ones((1, len(ids)), dtype=np.int64)}
        with torch.no_grad(): pt = torch.softmax(m(input_ids=torch.tensor([ids]), attention_mask=torch.ones(1, len(ids), dtype=torch.long)).logits, -1)[0, 1].item()
        sms, lo = s.run(['logits', 'call_logits'], feed); lo = lo[0]
        pq = float(np.exp(lo[1]) / np.exp(lo).sum()); d.append(abs(pt - pq)); n += (pt >= .5) != (pq >= .5); n9 += (pt >= .9) != (pq >= .9)
        if ref: sd.append(float(np.abs(sms - ref.run(['logits'], feed)[0]).max()))
print('windows', len(d), 'mean|d| %.4f' % np.mean(d), 'max %.3f' % np.max(d), 'flips@0.5', n, 'flips@0.9', n9)
if ref: print('SMS logits max diff vs reference', max(sd))
