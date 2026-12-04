"""Fine-tune the SMS scam model (FRAMERIA WangchanBERTa) on rolling windows of call transcripts."""
import json, random, sys, time, os, numpy as np, torch
from transformers import AutoModelForSequenceClassification
from tokenizers import Tokenizer
from gen import windows, asr_noise
S = os.environ.get('CALL_AI_WORK', '.')  # downloaded models live here
BASE = S + '/clf/models/FRAMERIA_cybersense-wangchanberta'
PREFIX = "Sender: SMS | "
MAXLEN = 128
torch.set_num_threads(4); torch.manual_seed(0)
tok = Tokenizer.from_file(BASE + '/tokenizer.json'); tok.no_padding(); tok.no_truncation()

def encode(text):
    ids = tok.encode(PREFIX + text).ids
    if len(ids) > MAXLEN:  # keep the start (<s> + prefix) and the most recent words
        head = tok.encode(PREFIX).ids[:-1]
        ids = head + ids[-(MAXLEN - len(head)):]
    return ids

def batchify(ids_list):
    L = max(len(x) for x in ids_list)
    a = np.ones((len(ids_list), L), dtype=np.int64)  # pad id 1
    m = np.zeros((len(ids_list), L), dtype=np.int64)
    for i, x in enumerate(ids_list): a[i, :len(x)] = x; m[i, :len(x)] = 1
    return torch.tensor(a), torch.tensor(m)

def make_windows(dialogues, r, use_asr=False):
    out = []
    for d in dialogues:
        lines = d['asr'] if use_asr else d['lines']
        tags = d.get('tags') or ['s' if d['label'] == 'scam' else 'n'] * len(lines)
        out += windows(list(zip(lines, tags)), d['label'], r, noisy=(d.get('noisy', False) and not use_asr))
    return out

def main(out_dir, epochs=2, freeze=8, lr=3e-5, extra=None, train_key='train'):
    r = random.Random(0)
    data = json.load(open('corpus.json', encoding='utf-8'))
    win = make_windows(data[train_key], r)
    if extra:
        for f in extra:
            win += make_windows(json.load(open(f, encoding='utf-8')), r, use_asr=True)
    pos = [w for w in win if w[1] == 1]; neg = [w for w in win if w[1] == 0]
    r.shuffle(pos); r.shuffle(neg)
    n = min(len(pos), len(neg), 4000)
    train = pos[:n] + neg[:int(n * 1.2)]
    r.shuffle(train)
    print('windows', len(win), 'pos', len(pos), 'neg', len(neg), 'train', len(train), flush=True)
    model = AutoModelForSequenceClassification.from_pretrained(BASE)
    for p in model.roberta.embeddings.parameters(): p.requires_grad = False
    for layer in model.roberta.encoder.layer[:freeze]:
        for p in layer.parameters(): p.requires_grad = False
    opt = torch.optim.AdamW([p for p in model.parameters() if p.requires_grad], lr=lr, weight_decay=0.01)
    bs = 16; steps = epochs * (len(train) // bs); step = 0
    sched = torch.optim.lr_scheduler.LambdaLR(opt, lambda s: min(1.0, (s + 1) / 50) * max(0.0, 1 - s / steps))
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
    out = sys.argv[1]
    kw = json.loads(sys.argv[2]) if len(sys.argv) > 2 else {}
    main(out, **kw)
