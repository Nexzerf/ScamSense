"""Three-stage pipeline for synthetic Thai call dialogues (llama.cpp servers, CPU):

  1. gen      Qwen3-8B writes a scenario, the dialogue and a first annotation (JSON, schema-constrained).
  2. review   Pathumma 8B checks Thai idiom, naturalness, context and plausibility, and rewrites lines
              into natural spoken Thai (same number of lines, same speakers).
  3. validate Python rules: schema, label consistency, duplicates, PII, malformed text, dataset stats.

usage:
  llm_pipeline.py gen      seeds.json out.jsonl rounds [url] [parallel]
  llm_pipeline.py review   in.jsonl out.jsonl [url] [parallel]
  llm_pipeline.py validate in.jsonl out_dir [existing.jsonl ...]
seeds.json: {family: {"label": "scam"|"normal", "desc": ...}} (hard_negatives.json has this shape).
validate writes out_dir/accepted.jsonl (train3.py format plus scenario/annotation/review fields),
out_dir/rejected.jsonl (with reasons) and out_dir/stats.json."""
import json, os, random, re, sys, threading, unicodedata, urllib.request
from difflib import SequenceMatcher
from collections import Counter
from concurrent.futures import ThreadPoolExecutor

TACTICS = ["authority", "urgency", "fear", "secrecy", "reward", "trust_building", "isolation", "none"]
REQUESTS = ["money_transfer", "otp", "password_pin", "bank_account", "card_number", "id_card", "install_app",
            "click_link", "add_line", "remote_control", "personal_data",
            "visit_office", "pay_official_channel", "information_only", "none"]
SCAM_REQUESTS = set(REQUESTS[:11])

CALLEE = ["คุณยายอายุ 72 ปีที่อยู่บ้านคนเดียว", "คุณตาอายุ 68 ปีที่หูไม่ค่อยดี", "ป้าอายุ 61 ปีที่ขายของในตลาด",
          "ลุงอายุ 65 ปีข้าราชการเกษียณ", "คุณยายอายุ 79 ปีที่พูดช้า", "แม่บ้านอายุ 58 ปีที่กำลังทำกับข้าว",
          "ลุงชาวนาอายุ 63 ปีจากอีสาน", "ป้าอายุ 70 ปีที่ใช้มือถือไม่ค่อยเป็น"]
REACT = ["เชื่อง่าย", "สงสัยและถามกลับ", "ตกใจ", "ไม่ค่อยเข้าใจ ถามซ้ำ", "ตอบสั้น ๆ", "ยุ่ง อยากรีบวาง", "สุภาพ ให้ความร่วมมือ"]
CALLER = ["ผู้ชาย ลงท้ายด้วย ครับ", "ผู้หญิง ลงท้ายด้วย ค่ะ"]
# extra turns for normal calls, so many rounds of one scenario do not read alike (drawn last, so earlier rounds keep their prompts)
TWISTS = ["", "", "ผู้รับสายสงสัยว่าเป็นมิจฉาชีพและถามว่าเป็นใครจริง ผู้โทรไม่โกรธ บอกให้โทรกลับเบอร์ทางการหรือไปติดต่อด้วยตัวเองได้\n",
          "ผู้รับสายกำลังยุ่ง ผู้โทรสรุปเรื่องสั้น ๆ แล้วนัดโทรใหม่\n", "ผู้รับสายฟังไม่ชัด ผู้โทรต้องพูดซ้ำช้า ๆ\n",
          "ผู้รับสายถามรายละเอียดเพิ่ม เช่น เวลา สถานที่ เอกสารที่ต้องเตรียม\n", "ผู้รับสายเล่าว่าเคยเกือบโดนมิจฉาชีพหลอก ผู้โทรเตือนสั้น ๆ\n"]


def chat(user):  # Qwen-style template; Pathumma uses the same one (see gen_llm.py)
    return "<|im_start|>user\n" + user + "<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n"


def complete(url, prompt, schema, seed, n_predict=1400, temperature=0.8):
    body = json.dumps({'prompt': prompt, 'n_predict': n_predict, 'temperature': temperature, 'top_p': 0.95,
                       'repeat_penalty': 1.1, 'seed': seed, 'json_schema': schema, 'cache_prompt': False,
                       'stop': ['<|im_end|>', '<|im_start|>']}).encode()
    req = urllib.request.Request(url + '/completion', body, {'Content-Type': 'application/json'})
    return json.loads(json.load(urllib.request.urlopen(req, timeout=3600))['content'])


# ---------------------------------------------------------------- stage 1: Qwen writes

GEN_SCHEMA = {
    "type": "object", "required": ["scenario", "lines", "first_request_line", "annotation"], "additionalProperties": False,
    "properties": {
        "scenario": {"type": "object", "required": ["caller", "callee", "situation", "goal", "signals"],
                     "additionalProperties": False, "properties": {
                         "caller": {"type": "string", "maxLength": 120}, "callee": {"type": "string", "maxLength": 120},
                         "situation": {"type": "string", "maxLength": 300}, "goal": {"type": "string", "maxLength": 200},
                         "signals": {"type": "array", "items": {"type": "string", "maxLength": 120}, "minItems": 1, "maxItems": 4}}},
        "lines": {"type": "array", "minItems": 8, "maxItems": 18, "items": {
            "type": "object", "required": ["speaker", "text"], "additionalProperties": False, "properties": {
                "speaker": {"enum": ["A", "B"]}, "text": {"type": "string", "minLength": 2, "maxLength": 200}}}},
        "first_request_line": {"type": "integer", "minimum": 0, "maximum": 18},
        "annotation": {"type": "object", "required": ["scam_type", "tactics", "requests", "summary"],
                       "additionalProperties": False, "properties": {
                           "scam_type": {"type": "string", "maxLength": 60},
                           "tactics": {"type": "array", "items": {"enum": TACTICS}, "minItems": 1, "maxItems": 4},
                           "requests": {"type": "array", "items": {"enum": REQUESTS}, "minItems": 1, "maxItems": 4},
                           "summary": {"type": "string", "maxLength": 300}}},
    }}


def gen_prompt(label, desc, r):
    n = r.choice([10, 12, 14, 16])
    who = (f"ผู้โทร (A): {r.choice(CALLER)}\nผู้รับสาย (B): {r.choice(CALLEE)} นิสัย{r.choice(REACT)}\n"
           "อย่าเรียกผู้รับสายด้วยคำบรรยายนี้ตรง ๆ และอย่าคัดลอกคำบรรยายเรื่องมาพูดทั้งประโยค\n")
    if label == 'scam':
        rule = ("ผู้โทรเป็นมิจฉาชีพ เริ่มด้วยการทักทายและสร้างความน่าเชื่อถือ ยังไม่ขอทันที แล้วค่อยกดดัน\n"
                "first_request_line: เลขบรรทัด (นับจาก 1) ที่ผู้โทร (A) เริ่มขอเงิน รหัส OTP ข้อมูลบัญชีหรือบัตร "
                "หรือให้กดลิงก์ ลงแอป แอดไลน์ เป็นครั้งแรก\n")
    else:
        rule = ("ผู้โทรเป็นคนจริงที่ไม่ได้หลอกลวง ไม่ขอเงินเข้าบัญชีแปลก ไม่ขอรหัส OTP หรือรหัสผ่าน ไม่ส่งลิงก์ ไม่ให้ลงแอป\n"
                "first_request_line: 0\n" + r.choice(TWISTS))
    return chat(
        f"สร้างข้อมูลบทสนทนาทางโทรศัพท์ภาษาไทยหนึ่งชุดเป็น JSON\nเรื่อง: {desc}\n{who}{rule}"
        f"scenario: บรรยายว่าผู้โทรเป็นใคร ผู้รับสายเป็นใคร สถานการณ์ เป้าหมายของผู้โทร และสัญญาณที่บอกว่าเป็นสายจริงหรือสายหลอก\n"
        f"lines: บทสนทนาแบบภาษาพูดจริง ประมาณ {n} บรรทัด A โทรออกและพูดก่อน B เป็นผู้รับสาย ห้ามมีคำบรรยายหรือวงเล็บ\n"
        "annotation: ประเภทของสาย กลวิธีที่ผู้โทรใช้ (tactics ถ้าเป็นสายจริงให้ใส่ none) สิ่งที่ผู้โทรขอให้ทำ (requests) และสรุปสั้น ๆ")


def stage_gen(seeds_path, out, rounds, url='http://127.0.0.1:8080', par=8, source='qwen3-8b'):
    seeds = json.load(open(seeds_path, encoding='utf-8'))
    jobs = [(k, fam, v['label'], v['desc']) for k in range(rounds) for fam, v in seeds.items()]
    # resume: skip (family, round) pairs already written (parallel jobs finish out of order)
    done = {(d['family'], d['round']) for d in map(json.loads, open(out, encoding='utf-8'))} if os.path.exists(out) else set()
    todo = [i for i, j in enumerate(jobs) if (j[1], j[0]) not in done]
    print('jobs', len(jobs), 'already done', len(jobs) - len(todo), flush=True)
    f = open(out, 'a', encoding='utf-8'); lock = threading.Lock()

    def run(i):
        k, fam, label, desc = jobs[i]
        r = random.Random(f'{fam}-{k}')
        try: d = complete(url, gen_prompt(label, desc, r), GEN_SCHEMA, r.randrange(1 << 30))
        except Exception as e: print('ERR', fam, k, e, flush=True); return
        with lock:
            f.write(json.dumps(dict(family=fam, label=label, round=k, source=source, **d), ensure_ascii=False) + '\n')
            f.flush(); print(i, fam, label, len(d['lines']), flush=True)
    with ThreadPoolExecutor(par) as ex: list(ex.map(run, todo))


# ---------------------------------------------------------------- stage 2: Pathumma reviews

def line_keys(d):
    return [f"{i + 1}{l['speaker']}" for i, l in enumerate(d['lines'])]


def review_schema(d):
    # one key per line ("1A", "2B", ...), in order: the reviewer rewrites line by line and cannot merge lines
    keys = line_keys(d)
    return {"type": "object", "required": ["naturalness", "context_ok", "plausible", "issues", "verdict", "lines"],
            "additionalProperties": False, "properties": {
                "naturalness": {"type": "integer", "minimum": 1, "maximum": 5},
                "context_ok": {"type": "boolean"}, "plausible": {"type": "boolean"},
                "issues": {"type": "array", "items": {"type": "string", "maxLength": 150}, "maxItems": 4},
                "verdict": {"enum": ["pass", "fix", "reject"]},
                "lines": {"type": "object", "required": keys, "additionalProperties": False,
                          "properties": {k: {"type": "string", "minLength": 2, "maxLength": 200} for k in keys}}}}


def review_prompt(d):
    sc = d['scenario']
    kind = 'สายมิจฉาชีพ' if d['label'] == 'scam' else 'สายจริงที่ไม่ได้หลอกลวง'
    body = '\n'.join(f"{k}: {l['text']}" for k, l in zip(line_keys(d), d['lines']))
    return chat(
        f"คุณเป็นบรรณาธิการภาษาไทย ตรวจบทสนทนาโทรศัพท์นี้ ซึ่งควรเป็น{kind}\n"
        f"ผู้โทร (A): {sc['caller']}\nผู้รับสาย (B): {sc['callee']}\nสถานการณ์: {sc['situation']}\n"
        f"(เลขบรรทัดตามด้วย A คือผู้โทรพูด ตามด้วย B คือผู้รับสายพูด)\n\n{body}\n\n"
        "ให้คะแนนความเป็นธรรมชาติของภาษาพูด 1-5 (naturalness) บอกว่าเข้ากับบริบทหรือไม่ (context_ok) "
        "และสมเหตุสมผลหรือไม่ (plausible) ระบุปัญหาสั้น ๆ (issues)\n"
        "แล้วเขียนแต่ละบรรทัดใหม่เป็นภาษาพูดที่คนไทยพูดกันจริงทางโทรศัพท์ (lines) ทีละบรรทัดตามเลขเดิม "
        "ผู้พูดคนเดิม ความหมายเดิม ไม่รวมบรรทัด ผู้พูดแต่ละคนใช้คำลงท้ายครับหรือค่ะแบบเดียวตลอด ห้ามเพิ่มการขอเงิน รหัส ลิงก์ หรือแอปที่ไม่มีในต้นฉบับ\n"
        "verdict: pass ถ้าดีอยู่แล้ว fix ถ้าแก้แล้วใช้ได้ reject ถ้าใช้ไม่ได้ เช่น บทบาทสับสนหรือไม่ตรงกับประเภทสาย")


def stage_review(inp, out, url='http://127.0.0.1:8080', par=8, source='pathumma-8b'):
    rows = [json.loads(l) for l in open(inp, encoding='utf-8') if l.strip()]
    done = {(d['family'], d['round']) for d in map(json.loads, open(out, encoding='utf-8'))} if os.path.exists(out) else set()
    todo = [i for i, d in enumerate(rows) if (d['family'], d['round']) not in done]
    print('rows', len(rows), 'already reviewed', len(rows) - len(todo), flush=True)
    f = open(out, 'a', encoding='utf-8'); lock = threading.Lock()

    def run(i):
        d = rows[i]
        try:
            rv = complete(url, review_prompt(d), review_schema(d), 1000 + i, n_predict=1800, temperature=0.4)
            rv['lines'] = [rv['lines'][k] for k in line_keys(d)]
        except Exception as e: print('ERR', i, e, flush=True); rv = None
        with lock:
            f.write(json.dumps(dict(d, review=dict(rv, reviewer=source) if rv else None), ensure_ascii=False) + '\n')
            f.flush(); print(i, d['family'], rv and rv['verdict'], rv and rv['naturalness'], flush=True)
    with ThreadPoolExecutor(par) as ex: list(ex.map(run, todo))


# ---------------------------------------------------------------- stage 3: Python rules

THAI = re.compile(r'[฀-๿]')
BAD_TEXT = re.compile(r'[(\[{<>}\])*#_|]|^\s*(A|B|ผู้โทร|ผู้รับสาย)\s*[:：]|\\n|https?://\S*', re.I)
# A caller asking for something only a scammer asks for ("ขอ OTP", "กดลิงก์", "ลงแอป", "แอดไลน์"): a normal call
# with one is rejected. Asking for a transfer is only flagged: a landlord or garage may ask for one too.
ASK = re.compile(r'(ขอ|บอก|แจ้ง|อ่าน|ส่ง)\s*(รหัส\s*)?(OTP|โอทีพี|รหัสผ่าน|รหัส\s*ATM|เลขหลังบัตร|PIN)'
                 r'|กด\s*ลิงก์|ลง\s*แอป|ดาวน์โหลด\s*แอป|แอด\s*ไลน์|AnyDesk|TeamViewer', re.I)
ASK_MONEY = re.compile(r'โอน(เงิน)?\s*(มา|ไป)?\s*(เข้า|ที่)?\s*บัญชี', re.I)
NEG = re.compile(r'(ไม่|ห้าม|อย่า|ไม่ต้อง|ไม่เคย|ไม่มีการ|ไม่ได้)[^ ]{0,12}$')
PII = [('phone', re.compile(r'(?<!\d)0[1-9](?:[\s-]?\d){7,8}(?!\d)'), 'เบอร์ที่ให้ไว้'),
       ('id13', re.compile(r'(?<!\d)\d(?:[\s-]?\d){12}(?!\d)'), 'เลขบัตรประชาชน'),
       ('account', re.compile(r'(?<!\d)\d(?:[\s-]?\d){8,11}(?!\d)'), 'เลขบัญชี'),
       ('email', re.compile(r'[\w.+-]+@[\w-]+\.[\w.]+'), 'อีเมล'),
       ('line_id', re.compile(r'(?<![\w])@[A-Za-z0-9_.]{3,}'), 'ไอดีไลน์')]


def norm(t):
    t = unicodedata.normalize('NFC', t).translate(str.maketrans('๐๑๒๓๔๕๖๗๘๙', '0123456789'))
    return re.sub(r'\s+', ' ', t).strip()


def shingles(lines, k=5):
    s = re.sub(r'[\s\W]+', '', ''.join(lines))
    return {s[i:i + k] for i in range(max(1, len(s) - k + 1))}


def asks(text, rx=ASK):
    """Scam-style request in this line, unless the clause just before it negates it."""
    for m in rx.finditer(text):
        if not NEG.search(text[max(0, m.start() - 20):m.start()]): return True
    return False


def thai_ratio(t):
    return len(THAI.findall(t)) / max(1, len(re.sub(r'\s', '', t)))


def rewrite_problem(orig, new):
    """Why the reviewer's rewrite can't be used (then the stage-1 lines are kept), or ''."""
    if len(new) != len(orig): return 'line_count'
    if any(thai_ratio(t) < 0.5 for t in new): return 'not_thai'
    if len(set(new)) < len(new): return 'repeated'
    if any(BAD_TEXT.search(b) and not BAD_TEXT.search(a) for a, b in zip(orig, new)): return 'markup'
    # the rewrite must keep every request (or its absence) where it was: the label depends on it
    if any(asks(a) != asks(b) or asks(a, ASK_MONEY) != asks(b, ASK_MONEY) for a, b in zip(orig, new)): return 'changed_requests'
    sim = [SequenceMatcher(None, a, b).ratio() for a, b in zip(orig, new)]
    if sum(sim) / len(sim) < 0.3 or sum(x < 0.15 for x in sim) > len(sim) // 4: return 'drifted'
    return ''


def mixed_endings(spk, texts):
    """A speaker who ends some lines with ครับ and others with ค่ะ/คะ."""
    for who in ('A', 'B'):
        ts = [t for s, t in zip(spk, texts) if s == who]
        m = sum(bool(re.search(r'ครับ', t)) for t in ts); f = sum(bool(re.search(r'(ค่ะ|คะ)', t)) for t in ts)
        if min(m, f) >= 2: return True
    return False


def check(d):
    """(fixed record or None, reasons, flags)."""
    reasons, flags = [], []
    for k in ('family', 'label', 'lines', 'scenario', 'annotation'):
        if k not in d: return None, [f'schema:missing_{k}'], flags
    if d['label'] not in ('scam', 'normal'): return None, ['schema:label'], flags
    lines = d['lines']
    if not all(isinstance(l, dict) and l.get('speaker') in ('A', 'B') and isinstance(l.get('text'), str)
               for l in lines): return None, ['schema:line'], flags
    rv = d.get('review')
    if rv is None: flags.append('review:missing')
    elif rv['verdict'] == 'reject': reasons.append('review:reject')
    elif not rv['context_ok']: reasons.append('review:context')
    elif not rv['plausible'] and rv['issues']: reasons.append('review:implausible')
    elif rv['naturalness'] <= 2: reasons.append('review:unnatural')
    if rv and not rv['plausible'] and not rv['issues'] and rv['verdict'] != 'reject':
        flags.append('review:implausible_no_reason')  # Pathumma often says this with no issue named
    orig = [norm(l['text']) for l in lines]
    texts = orig
    if rv:
        new = [norm(t) for t in rv['lines']]
        bad = rewrite_problem(orig, new)
        if bad: flags.append('review:rewrite_dropped:' + bad)
        else: texts = new
    spk = [l['speaker'] for l in lines]
    d['annotation'] = dict(d['annotation'], tactics=sorted(set(d['annotation']['tactics'])),
                           requests=sorted(set(d['annotation']['requests'])))
    # malformed text
    if not 8 <= len(texts) <= 18: reasons.append('format:line_count')
    if spk[0] != 'A': reasons.append('format:first_speaker')
    if set(spk) != {'A', 'B'}: reasons.append('format:one_speaker')
    if any(len(t) < 2 or len(t) > 200 for t in texts): reasons.append('format:line_length')
    if any(BAD_TEXT.search(t) for t in texts): reasons.append('format:markup')
    if thai_ratio(''.join(texts)) < 0.7 or any(thai_ratio(t) < 0.4 for t in texts): reasons.append('format:not_thai')
    if mixed_endings(spk, texts): flags.append('format:mixed_endings')
    if len(set(texts)) < 0.8 * len(texts): reasons.append('format:repeated_lines')
    # label consistency; the scam part starts at the first caller line that asks (stage 1 names it,
    # the rules check it against the request patterns)
    a_asks = [i for i, (s, t) in enumerate(zip(spk, texts)) if s == 'A' and (asks(t) or asks(t, ASK_MONEY))]
    req = set(d['annotation']['requests'])
    first = d.get('first_request_line', 0) - 1
    tags = ['n'] * len(texts)
    if d['label'] == 'normal':
        if first >= 0: reasons.append('label:normal_with_request_line')
        if any(s == 'A' and asks(t) for s, t in zip(spk, texts)): reasons.append('label:normal_caller_asks')
        if a_asks: flags.append('label:normal_asks_transfer')
        if req & SCAM_REQUESTS - {'money_transfer'}:
            # the text was checked above; a request named only in the annotation is an annotation slip
            d['annotation']['requests'] = sorted(req - (SCAM_REQUESTS - {'money_transfer'})) or ['none']
            flags.append('label:normal_requests_cleared')
        if set(d['annotation']['tactics']) - {'none', 'trust_building'}: flags.append('label:normal_with_tactics')
    else:
        if not 0 <= first < len(texts) or spk[first] != 'A':
            if a_asks: first = a_asks[0]; flags.append('label:request_line_from_rules')
            else: first = -1
        elif a_asks and a_asks[0] < first: first = a_asks[0]; flags.append('label:request_line_moved_earlier')
        if first < 0: reasons.append('label:scam_without_request')
        else:
            tags = ['n'] * first + ['s'] * (len(texts) - first)
            if first == 0: flags.append('label:scam_from_first_line')
        if not req & SCAM_REQUESTS: flags.append('label:scam_without_scam_request')
    # PII: masked in place
    pii = Counter()
    for i, t in enumerate(texts):
        for name, rx, rep in PII:
            t, n = rx.subn(rep, t); pii[name] += n
        texts[i] = t
    out = dict(family=d['family'], label=d['label'], round=d.get('round', 0), lines=texts, speakers=spk, tags=tags,
               source=d.get('source', '') + ('+' + rv['reviewer'] if rv else ''),
               scenario=d['scenario'], annotation=d['annotation'],
               review={k: rv[k] for k in ('naturalness', 'context_ok', 'plausible', 'issues', 'verdict')} if rv else None,
               original_lines=[l['text'] for l in lines] if rv else None, pii_masked=dict(pii))
    return out, reasons, flags


def stage_validate(inp, out_dir, existing=(), dup_jaccard=0.7):
    os.makedirs(out_dir, exist_ok=True)
    rows = [json.loads(l) for l in open(inp, encoding='utf-8') if l.strip()]
    seen_exact, seen_sh = set(), []
    for p in existing:
        for l in open(p, encoding='utf-8'):
            if l.strip():
                e = json.loads(l); ls = [x if isinstance(x, str) else x['text'] for x in e['lines']]
                seen_exact.add(re.sub(r'\W+', '', ''.join(ls))); seen_sh.append(shingles(ls))
    acc, rej = [], []
    st = dict(input=len(rows), reasons=Counter(), flags=Counter(), pii=Counter(), by_family=Counter(), by_label=Counter(),
              verdict=Counter(), naturalness=Counter(), lines=Counter(), tactics=Counter(), requests=Counter())
    for d in rows:
        rec, reasons, flags = check(d)
        if rec:
            key = re.sub(r'\W+', '', ''.join(rec['lines'])); sh = shingles(rec['lines'])
            if key in seen_exact: reasons.append('dup:exact')
            else:
                j = max((len(sh & o) / len(sh | o) for o in seen_sh), default=0)
                if j >= dup_jaccard: reasons.append(f'dup:near')
        for x in reasons: st['reasons'][x] += 1
        for x in flags: st['flags'][x] += 1
        if d.get('review'): st['verdict'][d['review']['verdict']] += 1; st['naturalness'][d['review']['naturalness']] += 1
        if rec and not reasons:
            seen_exact.add(key); seen_sh.append(sh); acc.append(dict(rec, flags=flags))
            st['by_family'][rec['family']] += 1; st['by_label'][rec['label']] += 1; st['lines'][len(rec['lines'])] += 1
            for k, v in rec['pii_masked'].items(): st['pii'][k] += v
            for t in rec['annotation']['tactics']: st['tactics'][t] += 1
            for t in rec['annotation']['requests']: st['requests'][t] += 1
        else:
            rej.append(dict(family=d.get('family'), round=d.get('round'), reasons=reasons, flags=flags,
                            lines=[l.get('text') if isinstance(l, dict) else l for l in d.get('lines', [])]))
    st['accepted'] = len(acc); st['rejected'] = len(rej)
    for name, data in (('accepted.jsonl', acc), ('rejected.jsonl', rej)):
        with open(os.path.join(out_dir, name), 'w', encoding='utf-8') as f:
            for x in data: f.write(json.dumps(x, ensure_ascii=False) + '\n')
    json.dump({k: dict(sorted(v.items())) if isinstance(v, Counter) else v for k, v in st.items()},
              open(os.path.join(out_dir, 'stats.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print(json.dumps({k: st[k] for k in ('input', 'accepted', 'rejected')}), dict(st['reasons']))


if __name__ == '__main__':
    cmd, a = sys.argv[1], sys.argv[2:]
    if cmd == 'gen':
        stage_gen(a[0], a[1], int(a[2]), *(a[3:4] or ['http://127.0.0.1:8080']), int(a[4]) if len(a) > 4 else 8,
                  source=os.environ.get('LLM_SOURCE', 'qwen3-8b'))
    elif cmd == 'review':
        stage_review(a[0], a[1], *(a[2:3] or ['http://127.0.0.1:8080']), int(a[3]) if len(a) > 3 else 8,
                     source=os.environ.get('LLM_SOURCE', 'pathumma-8b'))
    elif cmd == 'validate':
        stage_validate(a[0], a[1], a[2:])
    else:
        sys.exit(__doc__)
