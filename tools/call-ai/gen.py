import random, json, sys
from families import *

HELD_OUT = {"sim_misuse", "customs", "shop_refund", "court_debt",
            "bank_fraud_alert_real", "post_office", "debt_collector_real", "condo"}

SWAP = {'ภ': 'พ', 'ญ': 'ย', 'ศ': 'ส', 'ษ': 'ส', 'ธ': 'ท', 'ณ': 'น', 'ร': 'ล', 'ข': 'ค', 'ใ': 'ไ', 'ฏ': 'ต', 'ฎ': 'ด'}

def asr_noise(t, r):
    """Typical Thai speech-to-text errors: lost tone marks, sound-alike consonants, words run together."""
    out = []
    for c in t:
        if c in "่้๊๋์" and r.random() < 0.25: continue
        if c in SWAP and r.random() < 0.2: c = SWAP[c]
        out.append(c)
    t = ''.join(out)
    if r.random() < 0.5: t = t.replace(' ', '' if r.random() < 0.5 else ' ')
    if r.random() < 0.3:
        for part in ["ครับ", "ค่ะ", "นะ"]:
            t = t.replace(part, '')
    return t.strip()

def fill(s, ctx):
    return s.format(**ctx)

def dialogue(fam, stages, r):
    male = r.random() < 0.5
    ctx = dict(p="ครับ" if male else "ค่ะ", pn="ผม" if male else "ดิฉัน", name=r.choice(NAMES), agent=r.choice(AGENTS),
               amt=r.choice(AMOUNTS), bank=r.choice(BANKS), day=r.choice(DAYS), time=r.choice(TIMES))
    if fam in ("relative", "friend", "grandchild", "family_borrow_known"):
        ctx["p"] = "" if r.random() < 0.5 else ctx["p"]
    lines = []  # (text, tag)
    for _ in range(r.choice([1, 1, 2])):
        lines.append((fill(r.choice(OPEN), ctx), 'n'))
    for tag, variants in stages:
        if tag.startswith('?'):
            if r.random() > 0.6: continue
            tag = tag[1:]
        k = 1 if r.random() < 0.75 else 2
        for v in r.sample(variants, min(k, len(variants))):
            lines.append((fill(v, ctx), tag))
            if r.random() < 0.15:
                lines.append((fill(r.choice(FILL), ctx), 'n'))
    if r.random() < 0.5:
        lines.append((fill(r.choice(CLOSE_N), ctx), 'n'))
    # Speech-to-text splits and merges sentences differently from the speaker.
    out = []
    for t, tag in lines:
        if out and r.random() < 0.15:
            pt, ptag = out.pop()
            out.append((pt + ' ' + t, 's' if 's' in (ptag, tag) else 'n'))
        else:
            out.append((t, tag))
    return out

def windows(lines, label, r, noisy):
    res = []
    W = r.choice([3, 4, 6, 8, 12])
    for i in range(len(lines)):
        win = lines[max(0, i + 1 - W):i + 1]
        text = ' '.join(asr_noise(t, r) if noisy else t for t, _ in win)
        y = 1 if label == 'scam' and any(tag == 's' for _, tag in win) else 0
        res.append((text, y))
    return res

def build(n_per_family, seed, families_filter):
    r = random.Random(seed)
    items = []
    for label, fams in (("scam", SCAM), ("normal", NORMAL)):
        for fam, stages in fams.items():
            if not families_filter(fam): continue
            for k in range(n_per_family):
                d = dialogue(fam, stages, r)
                items.append(dict(family=fam, label=label, lines=[t for t, _ in d], tags=[g for _, g in d],
                                  noisy=r.random() < 0.6))
    return items

if __name__ == "__main__":
    out = sys.argv[1]
    data = dict(
        train=build(60, 1, lambda f: f not in HELD_OUT),
        heldout=build(30, 2, lambda f: f in HELD_OUT),
        full=build(60, 3, lambda f: True),
    )
    json.dump(data, open(out, 'w', encoding='utf-8'), ensure_ascii=False)
    for k, v in data.items():
        print(k, len(v), 'dialogues')
    r = random.Random(0)
    for d in data['train'][:2] + data['train'][-2:]:
        print(d['family'], d['label'], ' | '.join(d['lines']))
