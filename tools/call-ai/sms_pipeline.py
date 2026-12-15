"""Three-stage pipeline for synthetic Thai SMS / chat messages (llama.cpp servers, CPU), as llm_pipeline.py
does for calls:

  1. gen      Qwen3-8B writes 6 different messages for one scenario (JSON, schema-constrained).
  2. review   Pathumma 8B says for each message whether a Thai phone user could really receive it and
              whether it is a scam, without being told the intended label.
  3. validate Python rules: Thai text, length, scam messages need a way to act (link, number, LINE, code),
              genuine messages must not use link shorteners or ask for a code or password, duplicates.

usage:
  sms_pipeline.py gen      seeds.json out.jsonl rounds [url] [parallel]
  sms_pipeline.py review   in.jsonl out.jsonl [url] [parallel]
  sms_pipeline.py validate in.jsonl out.json
seeds.json: {family: {"label": "scam"|"ok", "desc": ...}} (sms_scenarios.json).
validate writes [{"text","label","split","src","family"}] for train_sms.py's "extra"
(split: round % 6 == 5 -> dev, else train)."""
import json, os, random, re, sys, threading, urllib.request
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor

SENDER = ["บริษัทหรือหน่วยงาน (ชื่อผู้ส่งเป็นตัวอักษร)", "เบอร์มือถือทั่วไป", "บัญชีไลน์หรือแชต", "ระบบอัตโนมัติ",
          "คนที่รู้จักกันหรืออ้างว่ารู้จัก"]
STYLE = ["สั้นมาก ไม่เกิน 60 ตัวอักษร", "ยาวปานกลาง", "ยาว มีรายละเอียด", "มีอีโมจิ", "มีคำภาษาอังกฤษปน",
         "ภาษาเป็นทางการ", "ภาษาพูดกันเอง", "สะกดผิดหรือเว้นวรรคแปลก ๆ บ้าง"]


def chat(user):  # Qwen-style template; Pathumma uses the same one (see gen_llm.py)
    return "<|im_start|>user\n" + user + "<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n"


def complete(url, prompt, schema, seed, n_predict=1200, temperature=0.9):
    body = json.dumps({'prompt': prompt, 'n_predict': n_predict, 'temperature': temperature, 'top_p': 0.95,
                       'repeat_penalty': 1.1, 'seed': seed, 'json_schema': schema, 'cache_prompt': False,
                       'stop': ['<|im_end|>', '<|im_start|>']}).encode()
    req = urllib.request.Request(url + '/completion', body, {'Content-Type': 'application/json'})
    return json.loads(json.load(urllib.request.urlopen(req, timeout=3600))['content'])


GEN_SCHEMA = {"type": "object", "required": ["messages"], "additionalProperties": False, "properties": {
    "messages": {"type": "array", "minItems": 6, "maxItems": 6, "items": {"type": "string", "minLength": 10, "maxLength": 320}}}}


def gen_prompt(label, desc, r):
    styles = r.sample(STYLE, 3)
    if label == 'scam':
        rule = ("ข้อความเป็นของมิจฉาชีพหรือเว็บผิดกฎหมาย ต้องมีช่องทางให้ผู้รับทำตาม เช่น ลิงก์ย่อหรือโดเมนแปลก ๆ "
                "เบอร์โทร ไอดีไลน์ หรือรหัสให้กด ใช้ชื่อโดเมนและไอดีที่แต่งขึ้นเองและไม่ซ้ำกัน\n")
    else:
        rule = ("ข้อความเป็นของจริง ไม่ใช่การหลอกลวง ไม่ขอรหัส OTP หรือรหัสผ่าน ไม่ขอให้โอนเงินเข้าบัญชีบุคคล "
                "ไม่ใช้ลิงก์ย่อ ถ้ามีลิงก์ให้เป็นเว็บทางการ เช่น .go.th .or.th .co.th หรือเว็บของบริษัทนั้นจริง\n")
    return chat(
        f"เขียน SMS หรือข้อความแชตภาษาไทย 6 ข้อความที่คนไทยอาจได้รับจริงบนมือถือ เป็น JSON\nเรื่อง: {desc}\n{rule}"
        f"ทั้ง 6 ข้อความต้องต่างกันจริง ๆ ทั้งผู้ส่ง ถ้อยคำ ตัวเลข และความยาว ลองใช้ลีลาเหล่านี้ปนกัน: {', '.join(styles)}\n"
        f"ผู้ส่งที่เป็นไปได้: {', '.join(r.sample(SENDER, 2))} ตัวเลข ชื่อ และจำนวนเงินให้แต่งใหม่ทุกข้อความ\n"
        "อย่าคัดลอกถ้อยคำจากคำอธิบายเรื่องไปใช้ตรง ๆ และอย่าขึ้นต้นข้อความด้วยคำเดียวกัน\n"
        "อย่าใส่คำอธิบาย อย่าบอกว่าเป็นข้อความหลอกหรือข้อความจริง เขียนเฉพาะตัวข้อความ")


def stage_gen(seeds_path, out, rounds, url='http://127.0.0.1:8080', par=8, source='qwen3-8b'):
    seeds = json.load(open(seeds_path, encoding='utf-8'))
    jobs = [(k, fam, v['label'], v['desc']) for k in range(rounds) for fam, v in seeds.items()]
    done = {(d['family'], d['round']) for d in map(json.loads, open(out, encoding='utf-8'))} if os.path.exists(out) else set()
    todo = [i for i, j in enumerate(jobs) if (j[1], j[0]) not in done]
    print('jobs', len(jobs), 'already done', len(jobs) - len(todo), flush=True)
    f = open(out, 'a', encoding='utf-8'); lock = threading.Lock()

    def run(i):
        k, fam, label, desc = jobs[i]
        r = random.Random(f'sms-{fam}-{k}')
        try: d = complete(url, gen_prompt(label, desc, r), GEN_SCHEMA, r.randrange(1 << 30))
        except Exception as e: print('ERR', fam, k, e, flush=True); return
        with lock:
            f.write(json.dumps(dict(family=fam, label=label, round=k, source=source, messages=d['messages']), ensure_ascii=False) + '\n')
            f.flush(); print(i, fam, label, flush=True)
    with ThreadPoolExecutor(par) as ex: list(ex.map(run, todo))


REVIEW_SCHEMA = {"type": "object", "required": ["items"], "additionalProperties": False, "properties": {
    "items": {"type": "array", "minItems": 6, "maxItems": 6, "items": {
        "type": "object", "required": ["realistic", "verdict"], "additionalProperties": False, "properties": {
            "realistic": {"type": "boolean"}, "verdict": {"enum": ["scam", "genuine", "unsure"]}}}}}}


def review_prompt(msgs):
    body = '\n'.join(f'{i + 1}. {m}' for i, m in enumerate(msgs))
    return chat("ตรวจข้อความภาษาไทย 6 ข้อความด้านล่าง ตอบเป็น JSON ตามลำดับข้อความ ข้อละหนึ่งรายการ\n"
                "realistic: true ถ้าคนไทยอาจได้รับข้อความแบบนี้จริงบนมือถือ false ถ้าภาษาแปลกจนไม่น่าใช่ หรือเนื้อหาขัดกันเอง\n"
                "verdict: scam ถ้าเป็นการหลอกลวงหรือชวนเล่นพนัน/เว็บผิดกฎหมาย genuine ถ้าเป็นข้อความจริงที่ไม่หลอกลวง "
                "unsure ถ้าตัดสินไม่ได้\n\n" + body)


def stage_review(inp, out, url='http://127.0.0.1:8080', par=8):
    rows = [json.loads(l) for l in open(inp, encoding='utf-8')]
    done = {(d['family'], d['round']) for d in map(json.loads, open(out, encoding='utf-8'))} if os.path.exists(out) else set()
    todo = [d for d in rows if (d['family'], d['round']) not in done]
    print('rows', len(rows), 'already done', len(rows) - len(todo), flush=True)
    f = open(out, 'a', encoding='utf-8'); lock = threading.Lock()

    def run(d):
        try: rv = complete(url, review_prompt(d['messages']), REVIEW_SCHEMA, 7, n_predict=400, temperature=0.2)['items']
        except Exception as e: print('ERR', d['family'], d['round'], e, flush=True); return
        with lock:
            f.write(json.dumps(dict(d, review=rv), ensure_ascii=False) + '\n'); f.flush()
    with ThreadPoolExecutor(par) as ex: list(ex.map(run, todo))


URL = re.compile(r'(?:https?://)?(?:[a-z0-9-]+\.)+[a-z]{2,}(?:/\S*)?', re.I)
SHORT = re.compile(r'bit\.ly|cutt\.ly|tinyurl|shorturl|t\.ly|rb\.gy|is\.gd|s\.id|goo\.gl', re.I)
ACTION = re.compile(r'(?:https?://|www\.|\.[a-z]{2,}/)|0\d{8,9}|0\d-\d{3}-\d{4}|@[a-z0-9_.]{3,}|ไลน์|line|แอด|ทัก|กด\s*\*|\*\d+[*#]', re.I)
ASKCODE = re.compile(r'(?:แจ้ง|บอก|ส่ง|กรอก|ยืนยัน)\S{0,6}\s*(?:รหัส\s*OTP|OTP|รหัสผ่าน|PIN)', re.I)


def thai_ratio(t):
    th = sum('฀' <= c <= '๿' for c in t); al = sum(c.isalpha() for c in t)
    return th / al if al else 0


def norm(t):
    return re.sub(r'[\s\d.,:;!?\-–()\[\]"\'/]+|https?://\S+', '', t.lower())


def stage_validate(inp, out):
    acc, st, seen, fam_seen = [], Counter(), set(), defaultdict(list)
    for d in map(json.loads, open(inp, encoding='utf-8')):
        rv = d.get('review') or []
        for i, m in enumerate(d['messages']):
            m = ' '.join(m.split()); r = rv[i] if i < len(rv) else None
            why = None
            if thai_ratio(m) < 0.5: why = 'not_thai'
            elif not 15 <= len(m) <= 320: why = 'length'
            elif r is None: why = 'no_review'
            elif not r['realistic']: why = 'review:unrealistic'
            elif (r['verdict'] == 'scam') != (d['label'] == 'scam') or r['verdict'] == 'unsure': why = 'review:label'
            elif d['label'] == 'scam' and not ACTION.search(m): why = 'scam_no_action'
            elif d['label'] == 'ok' and (SHORT.search(m) or (ASKCODE.search(m) and 'อย่า' not in m and 'ห้าม' not in m)): why = 'ok_asks'
            else:
                k = norm(m)
                if k in seen: why = 'dup'
                else:
                    a = set(k[j:j + 4] for j in range(len(k) - 3))
                    if any(len(a & b) / max(1, len(a | b)) > 0.6 for b in fam_seen[d['family']]): why = 'near_dup'
                    else: seen.add(k); fam_seen[d['family']].append(a)
            st[why or 'accepted'] += 1
            if why is None:
                acc.append(dict(text=m, label=d['label'], split='dev' if d['round'] % 6 == 5 else 'train',
                                src='gen_sms', family=d['family']))
    json.dump(acc, open(out, 'w', encoding='utf-8'), ensure_ascii=False)
    lab = Counter((a['split'], a['label']) for a in acc)
    print(json.dumps(dict(st), ensure_ascii=False), dict(lab))


if __name__ == '__main__':
    cmd, a = sys.argv[1], sys.argv[2:]
    if cmd == 'gen': stage_gen(a[0], a[1], int(a[2]), *(a[3:4] or []), *([int(a[4])] if len(a) > 4 else []))
    elif cmd == 'review': stage_review(a[0], a[1], *(a[2:3] or []), *([int(a[3])] if len(a) > 3 else []))
    elif cmd == 'validate': stage_validate(a[0], a[1])
