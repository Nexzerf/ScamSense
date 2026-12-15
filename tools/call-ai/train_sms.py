"""Fine-tune the SMS branch (layers 8-11 + classifier of the FRAMERIA model; 0-7 stay frozen so the
dual model can keep one shared trunk) on extra single-message data.
usage: train_sms.py out_dir '{"cores": "/path/cores.json", "core_rep": 4, "nv_n": 1500, "sb_n": 800, "lr": 1e-5,
                              "extra": "/path/extra.json", "extra_src": ["ttfn", "kaggle"]}'
Run in CALL_AI_WORK (nexvision/th.jsonl, scambench/*.parquet). cores.json: [{"text","label","split"}],
only split == "train" is used; label is "scam" or "ok" (other labels are skipped).
extra.json: [{"text","label","split","src"}] in the same form, one part per src (all srcs if extra_src is not given)."""
import json, random, sys, time, os, glob, torch
from transformers import AutoModelForSequenceClassification
from train import encode, batchify, BASE
from data3 import scambench_th, _test20, nexvision_th
torch.set_num_threads(int(os.environ.get('THREADS', '4'))); torch.manual_seed(0)

def collect(r, cores=None, core_rep=4, nv_n=1500, sb_n=800, extra=None, extra_src=None):
    parts = {}
    if extra:
        for d in json.load(open(extra, encoding='utf-8')):
            if d['split'] == 'train' and d['label'] in ('scam', 'ok') and (extra_src is None or d['src'] in extra_src):
                parts.setdefault(d['src'], []).append((d['text'], 1 if d['label'] == 'scam' else 0))
    if cores:
        c = [(d['text'], 1 if d['label'] == 'scam' else 0) for d in json.load(open(cores, encoding='utf-8'))
             if d['split'] == 'train' and d['label'] in ('scam', 'ok')]
        parts['cores'] = c * core_rep
    if nv_n and os.path.exists('nexvision/th.jsonl'):
        nv = [(t, y) for t, y, sp in nexvision_th('nexvision/th.jsonl') if sp == 'train']
        r.shuffle(nv); parts['nexvision'] = nv[:nv_n]
    if sb_n and glob.glob('scambench/*.parquet'):
        sb = [(t, y) for t, y, i in scambench_th(sorted(glob.glob('scambench/*.parquet'))) if not _test20(i)]
        r.shuffle(sb); parts['scambench'] = sb[:sb_n]
    for k, v in parts.items(): print(k, len(v), 'pos', sum(y for _, y in v), flush=True)
    return [x for v in parts.values() for x in v]

def main(out_dir, epochs=1, freeze=8, lr=1e-5, **kw):
    r = random.Random(0)
    train = collect(r, **kw); r.shuffle(train)
    print('train', len(train), flush=True)
    model = AutoModelForSequenceClassification.from_pretrained(BASE)
    for p in model.roberta.embeddings.parameters(): p.requires_grad = False
    for layer in model.roberta.encoder.layer[:freeze]:
        for p in layer.parameters(): p.requires_grad = False
    opt = torch.optim.AdamW([p for p in model.parameters() if p.requires_grad], lr=lr, weight_decay=0.01)
    bs = 16; steps = max(1, epochs * (len(train) // bs)); step = 0
    sched = torch.optim.lr_scheduler.LambdaLR(opt, lambda s: min(1.0, (s + 1) / 30) * max(0.0, 1 - s / steps))
    model.train(); t0 = time.time()
    for ep in range(epochs):
        r.shuffle(train)
        for i in range(0, len(train) - bs + 1, bs):
            b = train[i:i + bs]
            ids, m = batchify([encode(t) for t, _ in b])
            y = torch.tensor([l for _, l in b])
            loss = torch.nn.functional.cross_entropy(model(input_ids=ids, attention_mask=m).logits, y)
            loss.backward(); torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            opt.step(); sched.step(); opt.zero_grad(); step += 1
            if step % 50 == 0: print(f'ep {ep} step {step}/{steps} loss {loss.item():.3f} {time.time()-t0:.0f}s', flush=True)
    model.save_pretrained(out_dir)
    print('saved', out_dir, f'{time.time()-t0:.0f}s')

if __name__ == '__main__':
    main(sys.argv[1], **(json.loads(sys.argv[2]) if len(sys.argv) > 2 else {}))
