"""Joint model: one encoder trained on both tasks, with two heads (SMS and call), instead of a frozen shared
trunk plus a separate copy of the top layers for each task (export_dual.py with shared = 8).

Each batch holds one task. The SMS data are those of train_sms.py, the call windows those of train3.py.
The result is written as two Hugging Face model folders that share every encoder weight:
  <out>/sms   (encoder + SMS head)    <out>/call  (encoder + call head)
so `export_dual.py <out>/call <dir> 12` with SMS_DIR=<out>/sms makes the app's one-file model
(outputs `logits` and `call_logits`), and eval3.py / the SMS scorers read the folders as they are.

usage: train_joint.py out_dir '{"freeze": 0, "epochs": 2, "lr": 2e-5, "sms_rep": 2,
                                "sms": {...train_sms.collect args...}, "call": {...train3.collect args...}}'
Run in CALL_AI_WORK (as train3.py). Restartable: a checkpoint is written every CKPT_EVERY steps."""
import json, random, sys, time, os, copy, torch
from transformers import AutoModelForSequenceClassification
from train import encode, batchify, BASE
import train3, train_sms
torch.set_num_threads(int(os.environ.get('THREADS', '4'))); torch.manual_seed(0)


def batches(rows, task, bs, r):
    rows = rows[:]; r.shuffle(rows)
    return [(task, rows[i:i + bs]) for i in range(0, len(rows) - bs + 1, bs)]


def main(out_dir, epochs=2, freeze=0, lr=2e-5, sms_rep=2, bs=16, sms=None, call=None):
    r = random.Random(0)
    sms_rows = train_sms.collect(random.Random(0), **(sms or {})) * sms_rep
    call_rows = train3.collect(random.Random(0), **(call or {}))
    print('sms', len(sms_rows), 'call', len(call_rows), flush=True)
    model = AutoModelForSequenceClassification.from_pretrained(BASE)
    call_head = copy.deepcopy(model.classifier)  # both heads start from the SMS classifier
    for p in model.roberta.embeddings.parameters(): p.requires_grad = False
    for layer in model.roberta.encoder.layer[:freeze]:
        for p in layer.parameters(): p.requires_grad = False
    params = [p for p in model.parameters() if p.requires_grad] + list(call_head.parameters())
    opt = torch.optim.AdamW(params, lr=lr, weight_decay=0.01)
    plan = lambda: [b for b in batches(sms_rows, 'sms', bs, r) + batches(call_rows, 'call', bs, r)]
    per_ep = len(plan()); steps = epochs * per_ep; step = 0
    sched = torch.optim.lr_scheduler.LambdaLR(opt, lambda s: min(1.0, (s + 1) / 100) * max(0.0, 1 - s / steps))
    ck = out_dir.rstrip('/') + '.ckpt.pt'; every = int(os.environ.get('CKPT_EVERY', '200'))
    start_ep, start_j, order = 0, 0, None
    if os.path.exists(ck):
        c = torch.load(ck, weights_only=True)
        model.load_state_dict(c['model']); call_head.load_state_dict(c['call_head'])
        opt.load_state_dict(c['opt']); sched.load_state_dict(c['sched'])
        step, start_ep, start_j, order = c['step'], c['ep'], c['j'], c['order']
        r.setstate(c['r']); torch.set_rng_state(c['torch'])
        print('resumed at step', step, flush=True)

    def save_ckpt(ep, j):
        tmp = ck + '.tmp'
        torch.save({'model': model.state_dict(), 'call_head': call_head.state_dict(), 'opt': opt.state_dict(),
                    'sched': sched.state_dict(), 'step': step, 'ep': ep, 'j': j, 'order': order,
                    'r': r.getstate(), 'torch': torch.get_rng_state()}, tmp)
        os.replace(tmp, ck)
    model.train(); call_head.train(); t0 = time.time()
    for ep in range(start_ep, epochs):
        if order is None or ep != start_ep:
            order = plan(); r.shuffle(order); start_j = 0
        for j in range(start_j, len(order)):
            task, b = order[j]
            ids, m = batchify([encode(t) for t, _ in b])
            y = torch.tensor([l for _, l in b])
            h = model.roberta(input_ids=ids, attention_mask=m).last_hidden_state
            logits = model.classifier(h) if task == 'sms' else call_head(h)
            loss = torch.nn.functional.cross_entropy(logits, y)
            loss.backward(); torch.nn.utils.clip_grad_norm_(params, 1.0)
            opt.step(); sched.step(); opt.zero_grad(); step += 1
            if step % 100 == 0: print(f'ep {ep} step {step}/{steps} {task} loss {loss.item():.3f} {time.time()-t0:.0f}s', flush=True)
            if step % every == 0: save_ckpt(ep, j + 1)
        order = None
    model.eval()
    model.save_pretrained(out_dir + '/sms')
    model.classifier = call_head
    model.save_pretrained(out_dir + '/call')
    if os.path.exists(ck): os.remove(ck)
    print('saved', out_dir, f'{time.time()-t0:.0f}s')


if __name__ == '__main__':
    main(sys.argv[1], **(json.loads(sys.argv[2]) if len(sys.argv) > 2 else {}))
