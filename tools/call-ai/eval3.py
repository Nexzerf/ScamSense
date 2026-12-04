"""Score whole calls line by line with the app's 12-line window and report, per test set, how many
scam calls reach the threshold (and how early) and how many normal calls ever do.
usage: eval3.py model_dir [split=test] [extra.jsonl ...]   (run in CALL_AI_WORK)"""
import json, sys, glob, random, os, numpy as np, torch
from transformers import AutoModelForSequenceClassification
from train import encode, batchify
from data3 import load_jsonl, tsc_split, llm_split, afn_calls, callas_calls, split20, nexvision_th, scambench_th, _test20
torch.set_num_threads(4)

def scores(model, lines, W=12):
    texts = [' '.join(lines[max(0, i + 1 - W):i + 1]) for i in range(len(lines))]
    out = []
    with torch.no_grad():
        for k in range(0, len(texts), 32):
            ids, m = batchify([encode(t) for t in texts[k:k + 32]])
            out.append(torch.softmax(model(input_ids=ids, attention_mask=m).logits, -1)[:, 1].numpy())
    return np.concatenate(out)

def report(model, name, calls, key='lines', ts=(0.5, 0.9)):
    res = [(c['label'] == 'scam', scores(model, c[key])) for c in calls if len(c[key])]
    row = []
    for t in ts:
        sc = [p for s, p in res if s]; no = [p for s, p in res if not s]
        det = [p for p in sc if (p >= t).any()]
        at = np.mean([(np.argmax(p >= t) + 1) / len(p) for p in det]) if det else 0
        fa = sum(1 for p in no if (p >= t).any())
        row.append(f't={t}: scam {len(det)}/{len(sc)} ({len(det)/max(1,len(sc))*100:.1f}%) at {at*100:.0f}% | false {fa}/{len(no)} ({fa/max(1,len(no))*100:.1f}%)')
    print(f'{name:18s} ' + ' || '.join(row), flush=True)

def msgs(name, model, items, ts=(0.5, 0.9)):
    with torch.no_grad():
        ps = []
        for k in range(0, len(items), 32):
            ids, m = batchify([encode(t) for t, _ in items[k:k + 32]])
            ps.append(torch.softmax(model(input_ids=ids, attention_mask=m).logits, -1)[:, 1].numpy())
    p = np.concatenate(ps); y = np.array([y for _, y in items])
    row = [f't={t}: scam {int(((p >= t) & (y == 1)).sum())}/{int(y.sum())} | false {int(((p >= t) & (y == 0)).sum())}/{int((y == 0).sum())}' for t in ts]
    print(f'{name:18s} ' + ' || '.join(row), flush=True)

def afn(path_glob):
    """AntiFakeNews (CC BY-NC 4.0): private evaluation only, never training or redistribution."""
    calls = []
    for d in load_jsonl(sorted(glob.glob(path_glob))):
        lines = [t['text'] for t in d.get('turns') or []] or [l.split(':', 1)[-1].strip() for l in d['text'].splitlines() if l.strip()]
        calls.append(dict(label='scam' if d.get('label_scam') else 'normal', lines=lines))
    return calls

if __name__ == '__main__':
    model = AutoModelForSequenceClassification.from_pretrained(sys.argv[1]).eval()
    split = sys.argv[2] if len(sys.argv) > 2 else 'test'
    report(model, 'dev-clean', json.load(open('devcalls.json', encoding='utf-8')))
    report(model, 'dev-asr', json.load(open('devcalls_asr.json', encoding='utf-8')), key='asr')
    report(model, 'heldout-fam-clean', json.load(open('heldout_sub.json', encoding='utf-8')))
    report(model, 'heldout-fam-asr', json.load(open('heldout_asr.json', encoding='utf-8')), key='asr')
    llm = llm_split(load_jsonl(sorted(glob.glob('llm/*.jsonl'))))[split]
    report(model, f'llm-{split}', llm)
    try: report(model, f'llm-{split}-asr', json.load(open(f'llm_{split}_asr.json', encoding='utf-8')), key='asr')
    except FileNotFoundError: pass
    report(model, f'tsc-{split}', tsc_split(load_jsonl(sorted(glob.glob('tsc/*.jsonl'))), random.Random(3))[split])
    if glob.glob('afn/*.jsonl'):  # 20% by id never used in training
        report(model, 'afn-test', split20(afn_calls(sorted(glob.glob('afn/*with_scenario*.jsonl')) + sorted(glob.glob('afn/sonnet_*.jsonl'))))['test'])
    if os.path.exists('callas/dataset.csv'):
        report(model, 'callas-test', split20(callas_calls('callas/dataset.csv'))['test'])
    if os.path.exists('nexvision/th.jsonl'):  # single messages: scam vs look-alike legitimate/awareness
        msgs('nexvision-test', model, [(t, y) for t, y, sp in nexvision_th('nexvision/th.jsonl') if sp == 'test'])
    if glob.glob('scambench/*.parquet'):
        msgs('scambench-test', model, [(t, y) for t, y, i in scambench_th(sorted(glob.glob('scambench/*.parquet'))) if _test20(i)])
    if os.path.exists('real_clips.json'):  # transcripts of recorded real scam calls (scam only)
        report(model, 'real-clips', json.load(open('real_clips.json', encoding='utf-8')))
