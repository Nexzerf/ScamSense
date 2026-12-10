"""Round 3: fine-tune the call branch (layers 8-11 + classifier; 0-7 stay frozen and shared with the
SMS head) on the template corpus plus LLM dialogues plus ThaiScamCall transcripts.
usage: train3.py out_dir '{"epochs": 2, "tsc_pos": 6000, "llm": true, "tsc": true}'
Run in CALL_AI_WORK with corpus.json, train_asr.json, llm/*.jsonl and tsc/*.jsonl."""
import json, random, sys, time, os, glob, torch
from transformers import AutoModelForSequenceClassification
from train import encode, batchify, BASE, make_windows
from data3 import load_jsonl, tsc_split, llm_split, windows3, afn_calls, callas_calls, split20, scambench_th, _test20, nexvision_th
torch.set_num_threads(int(os.environ.get('THREADS', '4'))); torch.manual_seed(0)

def balanced(win, n_pos, neg_ratio, r):
    pos = [w for w in win if w[1] == 1]; neg = [w for w in win if w[1] == 0]
    r.shuffle(pos); r.shuffle(neg)
    return pos[:n_pos] + neg[:int(n_pos * neg_ratio)]

def collect(r, llm=True, tsc=True, afn=True, callas=True, scambench=True, tpl_pos=4000, llm_pos=8000, tsc_pos=6000,
            afn_pos=5000, callas_pos=1500, sb_n=800, nv_n=1500, llm_noisy=0.6, llm_neg=1.3, all_data=False):
    """all_data: the final model also learns from every test/dev split and every held-out family."""
    pick = (lambda sp: [c for v in sp.values() for c in v]) if all_data else (lambda sp: sp['train'])
    data = json.load(open('corpus.json', encoding='utf-8'))
    tpl = make_windows(data['full' if all_data else 'train'], r) + make_windows(json.load(open('train_asr.json', encoding='utf-8')), r, use_asr=True)
    if all_data:
        for f, key in (('heldout_sub.json', 'lines'), ('heldout_asr.json', 'asr'), ('devcalls.json', 'lines'), ('devcalls_asr.json', 'asr'), ('real_clips.json', 'lines')):
            if os.path.exists(f):
                tpl += make_windows([dict(c, lines=c[key], tags=c.get('tags') if len(c.get('tags') or []) == len(c[key]) else None)
                                     for c in json.load(open(f, encoding='utf-8'))], r)
    parts = {'template': balanced(tpl, tpl_pos, 1.2, r)}
    if llm:
        rows = pick(llm_split(load_jsonl(sorted(glob.glob('llm/*.jsonl')))))
        w = []
        for d in rows:
            w += windows3(d, r)
            if r.random() < llm_noisy: w += windows3(d, r, noisy=True)
        parts['llm'] = balanced(w, llm_pos, llm_neg, r)
    if tsc:
        rows = pick(tsc_split(load_jsonl(sorted(glob.glob('tsc/*.jsonl'))), random.Random(3)))
        w = []
        for c in rows: w += windows3(c, r, tsc=True)
        parts['tsc'] = balanced(w, tsc_pos, 1.2, r)
    def calls_windows(calls, noisy_p):
        w = []
        for d in calls:
            w += windows3(d, r)
            if r.random() < noisy_p: w += windows3(d, r, noisy=True)
        return w
    if afn and glob.glob('afn/*.jsonl'):
        calls = afn_calls(sorted(glob.glob('afn/*with_scenario*.jsonl')) + sorted(glob.glob('afn/sonnet_*.jsonl')))
        parts['afn'] = balanced(calls_windows(pick(split20(calls)), 0.6), afn_pos, 1.3, r)
    if callas and os.path.exists('callas/dataset.csv'):
        parts['callas'] = balanced(calls_windows(pick(split20(callas_calls('callas/dataset.csv'))), 0.6), callas_pos, 1.3, r)
    if scambench and glob.glob('scambench/*.parquet'):
        sb = [(t, y) for t, y, i in scambench_th(sorted(glob.glob('scambench/*.parquet'))) if all_data or not _test20(i)]
        r.shuffle(sb); parts['scambench'] = sb[:sb_n]
    if nv_n and os.path.exists('nexvision/th.jsonl'):
        nv = [(t, y) for t, y, sp in nexvision_th('nexvision/th.jsonl') if all_data or sp != 'test']
        r.shuffle(nv); parts['nexvision'] = nv[:nv_n]
    for k, v in parts.items(): print(k, len(v), 'pos', sum(y for _, y in v), flush=True)
    return [x for v in parts.values() for x in v]

def main(out_dir, epochs=2, freeze=8, lr=3e-5, init=None, **kw):
    r = random.Random(0)
    train = collect(r, **kw); r.shuffle(train)
    print('train', len(train), flush=True)
    model = AutoModelForSequenceClassification.from_pretrained(init or BASE)
    for p in model.roberta.embeddings.parameters(): p.requires_grad = False
    for layer in model.roberta.encoder.layer[:freeze]:
        for p in layer.parameters(): p.requires_grad = False
    opt = torch.optim.AdamW([p for p in model.parameters() if p.requires_grad], lr=lr, weight_decay=0.01)
    bs = 16; steps = epochs * (len(train) // bs); step = 0
    sched = torch.optim.lr_scheduler.LambdaLR(opt, lambda s: min(1.0, (s + 1) / 100) * max(0.0, 1 - s / steps))
    # Checkpoints, so a run cut short (the machine restarted) continues where it stopped.
    ck = out_dir.rstrip('/') + '.ckpt.pt'; every = int(os.environ.get('CKPT_EVERY', '300'))
    trainable = {n for n, p in model.named_parameters() if p.requires_grad}
    start_ep, start_i, resumed = 0, 0, False
    if os.path.exists(ck):
        c = torch.load(ck, weights_only=False)
        model.load_state_dict(c['model'], strict=False); opt.load_state_dict(c['opt']); sched.load_state_dict(c['sched'])
        step, start_ep, start_i, train = c['step'], c['ep'], c['i'], c['train']
        r.setstate(c['r']); torch.set_rng_state(c['torch']); resumed = True
        print('resumed at step', step, flush=True)
    def save_ckpt(ep, i):
        tmp = ck + '.tmp'
        torch.save({'model': {n: t for n, t in model.state_dict().items() if n in trainable}, 'opt': opt.state_dict(),
                    'sched': sched.state_dict(), 'step': step, 'ep': ep, 'i': i, 'train': train,
                    'r': r.getstate(), 'torch': torch.get_rng_state()}, tmp)
        os.replace(tmp, ck)
    model.train(); t0 = time.time()
    for ep in range(start_ep, epochs):
        if not (resumed and ep == start_ep): r.shuffle(train)
        for i in range(start_i if resumed and ep == start_ep else 0, len(train) - bs + 1, bs):
            b = train[i:i + bs]
            ids, m = batchify([encode(t) for t, _ in b])
            y = torch.tensor([l for _, l in b])
            loss = torch.nn.functional.cross_entropy(model(input_ids=ids, attention_mask=m).logits, y)
            loss.backward(); torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            opt.step(); sched.step(); opt.zero_grad(); step += 1
            if step % 100 == 0: print(f'ep {ep} step {step}/{steps} loss {loss.item():.3f} {time.time()-t0:.0f}s', flush=True)
            if step % every == 0: save_ckpt(ep, i + bs)
    model.save_pretrained(out_dir)
    if os.path.exists(ck): os.remove(ck)
    print('saved', out_dir, f'{time.time()-t0:.0f}s')

if __name__ == '__main__':
    main(sys.argv[1], **(json.loads(sys.argv[2]) if len(sys.argv) > 2 else {}))
