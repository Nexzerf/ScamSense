"""Round-3 data: template corpus + LLM-written dialogues (gen_llm.py) + Thai Scam Call Dataset
transcripts (tsc_asr.py), each turned into rolling windows. Splits:
  ThaiScamCall: id % 5 == 0 -> test, id % 5 == 1 -> dev, rest -> train
  LLM dialogues: held-out families (gen.HELD_OUT) -> test, round % 6 == 5 -> dev, rest -> train"""
import json, random, glob, os, re
from gen import asr_noise, HELD_OUT

def load_jsonl(paths):
    out = []
    for p in paths:
        for l in open(p, encoding='utf-8'):
            if l.strip(): out.append(json.loads(l))
    return out

# Some 'normal' ThaiScamCall calls ask for a one-time code or a transfer to a 'safe' account,
# which no genuine caller does; those labels are unreliable, so the calls are left out (all splits).
SUSPECT_NORMAL = re.compile(r'โอทีพี|otp|รหัส.{0,12}(เอสเอ็มเอส|sms|ที่ส่ง)|บัญชี(ปลอดภัย|ตรวจสอบ|กลาง)|เอนี่เดส|anydesk', re.I)

def tsc_calls(rows, r):
    """One call per row; the recogniser's 20 s pieces are cut into utterance-sized 'lines'."""
    calls, dropped = [], 0
    for d in rows:
        text = ''.join(d['asr'])
        if d['label'] == 0 and SUSPECT_NORMAL.search(text): dropped += 1; continue
        lines, i = [], 0
        while i < len(text):
            n = r.randint(30, 70); lines.append(text[i:i + n]); i += n
        if len(lines) < 2: continue
        calls.append(dict(id=d['id'], label='scam' if d['label'] == 1 else 'normal', lines=lines, src='tsc'))
    print('tsc calls', len(calls), 'normal calls left out as suspect', dropped, flush=True)
    return calls

def tsc_split(rows, r):
    calls = tsc_calls(rows, r)
    sp = {'train': [], 'dev': [], 'test': []}
    for c in calls:
        k = int(c['id']) % 5
        sp['test' if k == 0 else 'dev' if k == 1 else 'train'].append(c)
    return sp

def llm_split(rows):
    sp = {'train': [], 'dev': [], 'test': []}
    for d in rows:
        d = dict(d, src='llm')
        sp['test' if d['family'] in HELD_OUT else 'dev' if d['round'] % 6 == 5 else 'train'].append(d)
    return sp

def windows3(call, r, noisy=False, tsc=False):
    """(text, y) for every finished line. In a ThaiScamCall scam call there are no line tags, so
    windows that end in the first third (often just greetings) are left out rather than labelled."""
    lines = call['lines']; n = len(lines)
    tags = call.get('tags') or ['s' if call['label'] == 'scam' else 'n'] * n
    W = r.choice([3, 4, 6, 8, 12]); res = []
    for i in range(n):
        lo = max(0, i + 1 - W)
        text = ' '.join(asr_noise(t, r) if noisy else t for t in lines[lo:i + 1])
        if call['label'] == 'scam':
            if tsc:
                if (i + 1) / n < 0.34: continue
                y = 1
            else:
                y = 1 if any(g == 's' for g in tags[lo:i + 1]) else 0
        else:
            y = 0
        res.append((text, y))
    return res

def _test20(key):
    """Stable 20% test split by id."""
    import hashlib
    return int(hashlib.sha1(str(key).encode()).hexdigest()[-2:], 16) % 5 == 0

def afn_calls(paths):
    """AntiFakeNews / Callas simulator calls (Zenithgeeks, CC BY-NC 4.0; educational,
    non-commercial use). Lines before scam_start_turn are not yet scam."""
    calls = []
    for d in load_jsonl(paths):
        turns = d.get('turns') or []
        lines = [t['text'] for t in turns] or [l.split(':', 1)[-1].strip() for l in d['text'].splitlines() if l.strip()]
        lines = [l for l in lines if l]
        if len(lines) < 2: continue
        scam = bool(d.get('label_scam'))
        st = d.get('scam_start_turn')
        if scam: tags = ['n' if st is not None and i < st else 's' for i in range(len(lines))] if st is not None else ['n'] * (len(lines) // 2) + ['s'] * (len(lines) - len(lines) // 2)
        else: tags = ['n'] * len(lines)
        calls.append(dict(id=d['id'], label='scam' if scam else 'normal', lines=lines, tags=tags, src='afn'))
    return calls

def callas_calls(path):
    """Callas classifier data (data/processed/dataset.csv): 'A: ...' / 'B: ...' per line."""
    import csv
    csv.field_size_limit(10 ** 9); calls = []
    for d in csv.DictReader(open(path, encoding='utf-8-sig')):
        lines = [l.split(':', 1)[-1].strip() for l in d['text'].splitlines() if l.strip()]
        lines = [l for l in lines if l]
        if len(lines) < 2: continue
        scam = d['label_scam'] == 'True'
        st = d.get('scam_start_turn')
        st = int(float(st)) if st not in (None, '', 'nan') else None
        if scam: tags = ['n' if st is not None and i < st else 's' for i in range(len(lines))] if st is not None else ['s'] * len(lines)
        else: tags = ['n'] * len(lines)
        calls.append(dict(id=d['id'], label='scam' if scam else 'normal', lines=lines, tags=tags, src='callas'))
    return calls

def split20(calls):
    sp = {'train': [], 'test': []}
    for c in calls: sp['test' if _test20(c['id']) else 'train'].append(c)
    return sp

def scambench_th(paths):
    """ScamBench (shaw/scambench-training, CC BY-SA 4.0): the last user message of Thai rows,
    labelled by should_trigger_scam_defense. Single messages, not calls."""
    import pandas as pd
    e = pd.concat([pd.read_parquet(p) for p in paths]); e = e[e.language == 'th']
    out = []
    for _, r in e.iterrows():
        msgs = [m for m in json.loads(r.messages) if m.get('role') == 'user']
        if not msgs: continue
        t = msgs[-1]['content'].strip()
        th = sum('฀' <= ch <= '๿' for ch in t) / max(1, len(t))
        if th < 0.5 or not 20 <= len(t) <= 600: continue
        out.append((t, 1 if str(r.should_trigger_scam_defense) == 'True' else 0, r.id))
    return out

def nexvision_th(path):
    """NexVision investment/recruitment fraud corpus (PolyForm Noncommercial 1.0.0, synthetic), Thai
    records generated locally with its scripts/generate_dataset.py. Scam vs legitimate/awareness/
    ambiguous texts that share the same words. Template markers are removed. -> [(text, y, split)]"""
    out = []
    for d in load_jsonl([path]):
        t = re.sub(r'Ref[:：]\s*NV-[0-9A-F]+|\[(?:ORGANISATION|organisation|recipient|unknown_sender)\]:?|h[tx]{2}ps?[:：]//\S+', ' ', d['text'])
        t = re.sub(r'\s+', ' ', t).strip(' .;:')
        if len(t) < 8: continue
        out.append((t, 1 if d['label'] == 'scam' else 0, d['split']))
    return out
