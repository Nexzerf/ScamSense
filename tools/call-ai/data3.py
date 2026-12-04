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
