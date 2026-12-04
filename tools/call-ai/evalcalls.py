"""Score whole calls utterance by utterance with a rolling window, like LiveCallMonitor would."""
import json, sys, numpy as np, torch
from transformers import AutoModelForSequenceClassification
from train import encode, batchify, BASE
torch.set_num_threads(4)

def call_scores(model, lines, W=6):
    texts = [' '.join(lines[max(0, i + 1 - W):i + 1]) for i in range(len(lines))]
    with torch.no_grad():
        ids, m = batchify([encode(t) for t in texts])
        p = torch.softmax(model(input_ids=ids, attention_mask=m).logits, -1)[:, 1].numpy()
    return p

def report(model, name, calls, key='lines', thresholds=(0.3, 0.5, 0.8)):
    res = []
    for c in calls:
        ps = call_scores(model, c[key])
        res.append((c['label'], ps))
    out = []
    for t in thresholds:
        sc = [ps for l, ps in res if l == 'scam']; no = [ps for l, ps in res if l != 'scam']
        det = [ps for ps in sc if (ps >= t).any()]
        at = np.mean([(np.argmax(ps >= t) + 1) / len(ps) for ps in det]) if det else 0
        fa = sum(1 for ps in no if (ps >= t).any())
        out.append(f't={t}: scam {len(det)}/{len(sc)} at {at*100:.0f}% | normal false {fa}/{len(no)}')
    print(f'{name:22s} ' + ' || '.join(out), flush=True)
    return res

def load(path):
    return AutoModelForSequenceClassification.from_pretrained(path).eval()

if __name__ == '__main__':
    model = load(sys.argv[1] if len(sys.argv) > 1 else BASE)
    data = json.load(open('corpus.json', encoding='utf-8'))
    dev = json.load(open('devcalls.json', encoding='utf-8'))
    report(model, 'dev-clean', dev)
    try: report(model, 'dev-asr', json.load(open('devcalls_asr.json', encoding='utf-8')), key='asr')
    except FileNotFoundError: pass
    report(model, 'heldout-fam-clean', json.load(open('heldout_sub.json', encoding='utf-8')))
    try: report(model, 'heldout-fam-asr', json.load(open('heldout_asr.json', encoding='utf-8')), key='asr')
    except FileNotFoundError: pass
