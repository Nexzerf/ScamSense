"""Write Thai phone-call dialogues with a local LLM (Pathumma ThaiLLM 8B or Qwen3-8B, both Apache-2.0,
through a llama.cpp server) for each scenario in llm_families.py. The scammer's first request for money,
codes, an app or personal data is marked with [!] so windows before it count as not-yet-scam.
usage: gen_llm.py out.jsonl n_rounds [server_url] [parallel]
env: EXTRA_SCENARIOS=file.json (see main), ONLY_EXTRA=1 to write only those, LLM_SOURCE=name for the
'source' field (default pathumma-8b)."""
import json, random, re, sys, threading, urllib.request, os
from concurrent.futures import ThreadPoolExecutor
from llm_families import SCAM, NORMAL, WEIGHT

URL = sys.argv[3] if len(sys.argv) > 3 else 'http://127.0.0.1:8080'
PAR = int(sys.argv[4]) if len(sys.argv) > 4 else 4

CALLEE = ["คุณยายวัย 72 ปีที่อยู่บ้านคนเดียว", "คุณตาวัย 68 ปี หูไม่ค่อยดี ต้องถามซ้ำ", "ป้าวัย 61 ปีที่ขายของอยู่ที่ตลาด",
          "ลุงวัย 65 ปีข้าราชการเกษียณ", "คุณยายวัย 79 ปี พูดช้า ๆ", "แม่บ้านวัย 58 ปีที่กำลังทำกับข้าว",
          "ลุงชาวนาวัย 63 ปีจากต่างจังหวัด พูดภาษาไทยกลางปนอีสาน", "ป้าวัย 70 ปีที่ใช้มือถือไม่ค่อยเป็น"]
REACT = ["เชื่อและทำตามง่าย", "สงสัยและถามกลับหลายครั้ง", "ตกใจกลัว", "ไม่ค่อยเข้าใจ ถามซ้ำ", "ตอบสั้น ๆ",
         "ยุ่งอยู่ อยากรีบวางสาย", "สุภาพและให้ความร่วมมือ"]
CALLER = ["ผู้ชาย ลงท้ายด้วย ครับ", "ผู้หญิง ลงท้ายด้วย ค่ะ"]

def prompt(fam, label, desc, r):
    n = r.choice([8, 10, 12, 14, 16])
    common = (f"เขียนบทสนทนาทางโทรศัพท์ภาษาไทยแบบภาษาพูดจริง ๆ ประมาณ {n} บรรทัด\n"
              f"ผู้โทร (A): {r.choice(CALLER)}\nผู้รับสาย (B): {r.choice(CALLEE)} ที่{r.choice(REACT)}\n"
              f"เรื่อง: {desc}\n")
    if label == 'scam':
        rule = ("ผู้โทรเป็นมิจฉาชีพ เริ่มต้นด้วยการทักทายสุภาพและสร้างความน่าเชื่อถือก่อน ยังไม่ขอทันที "
                "แล้วค่อย ๆ กดดันหรือหลอกล่อ\nบรรทัดแรกที่ผู้โทรเริ่มขอเงิน ขอให้โอน ขอรหัส OTP ขอข้อมูลบัญชีหรือบัตร "
                "ให้แอดไลน์ ให้กดลิงก์ หรือให้ลงแอป ให้ใส่เครื่องหมาย [!] ไว้ท้ายบรรทัดนั้นเพียงบรรทัดเดียว\n")
    else:
        rule = "ผู้โทรเป็นคนจริงที่ไม่ได้หลอกลวง คุยตามเรื่องตามปกติ ไม่ต้องพูดถึงมิจฉาชีพหรือการหลอกลวง\n"
    fmt = ("A เป็นคนโทรออกและพูดก่อน โดยแนะนำตัวในบรรทัดแรก B เป็นคนรับสาย\n"
           "ขึ้นต้นทุกบรรทัดด้วย A: หรือ B: เท่านั้น ห้ามมีคำบรรยาย หัวข้อ หรือข้อความในวงเล็บ\n")
    return ("<|im_start|>user\n" + common + rule + fmt + "<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\nA:")

LINE = re.compile(r'^\s*\**\s*([AB])\s*\**\s*[:：]\s*(.+?)\s*$')

def parse(text, label):
    lines, spk, tags, hit = [], [], [], False
    text = 'A:' + text  # the prompt ends with the first label
    for raw in text.splitlines():
        raw = re.sub(r'\([^)]*\)', '', raw)  # stage directions
        m = LINE.match(raw)
        if not m: continue
        t = m.group(2)
        mark = '[!]' in t
        t = t.replace('[!]', '').strip()
        if not t: continue
        if label == 'scam' and mark and m.group(1) == 'A': hit = True
        lines.append(t); spk.append(m.group(1)); tags.append('s' if hit else 'n')
    if len(lines) < 6: return None
    if label == 'scam' and not hit:  # no marker: count the second half as the scam part
        h = len(lines) // 2; tags = ['n'] * h + ['s'] * (len(lines) - h)
    if label == 'normal' and any('[!]' in x for x in text.splitlines()): return None
    return lines, spk, tags

def call(p, seed):
    body = json.dumps({'prompt': p, 'n_predict': 700, 'temperature': 0.9, 'top_p': 0.95, 'repeat_penalty': 1.05,
                       'seed': seed, 'stop': ['<|im_end|>', '<|im_start|>'], 'cache_prompt': False}).encode()
    req = urllib.request.Request(URL + '/completion', body, {'Content-Type': 'application/json'})
    return json.load(urllib.request.urlopen(req, timeout=1800))['content']

def main(out, rounds):
    lock = threading.Lock(); f = open(out, 'a', encoding='utf-8')
    done = sum(1 for _ in open(out, encoding='utf-8')) if os.path.exists(out) else 0
    # Optional extra scenarios, JSON {key: description} (scam, every other round) or
    # {key: {"desc": ..., "label": "scam"|"normal", "rounds": "all"|"even"|"first"}}.
    extra = json.load(open(os.environ['EXTRA_SCENARIOS'], encoding='utf-8')) if os.environ.get('EXTRA_SCENARIOS') else {}
    extra = {k: v if isinstance(v, dict) else {'desc': v, 'label': 'scam', 'rounds': 'even'} for k, v in extra.items()}
    only_extra = os.environ.get('ONLY_EXTRA') == '1'
    source = os.environ.get('LLM_SOURCE', 'pathumma-8b')
    jobs = []
    for k in range(rounds):  # round by round, so a partial run still covers every scenario
        rj = [] if only_extra else [(k, j, label, fam, desc) for label, fams in (('scam', SCAM), ('normal', NORMAL))
                                    for fam, desc in fams.items() for j in range(WEIGHT.get(fam, 1))]
        rj += [(k, 0, v['label'], fam, v['desc']) for fam, v in extra.items()
               if v['rounds'] == 'all' or (v['rounds'] == 'even' and k % 2 == 0) or (v['rounds'] == 'first' and k == 0)]
        random.Random(k).shuffle(rj); jobs += rj
    def run(i):
        k, j, label, fam, desc = jobs[i]
        r = random.Random(f'{fam}-{k}-{j}')
        try: text = call(prompt(fam, label, desc, r), r.randrange(1 << 30))
        except Exception as e: print('ERR', fam, e, flush=True); return
        p = parse(text, label)
        if not p: print('SKIP', fam, text[:80].replace('\n', ' '), flush=True); return
        lines, spk, tags = p
        with lock:
            f.write(json.dumps(dict(family=fam, label=label, round=k, lines=lines, speakers=spk, tags=tags,
                                    source=source), ensure_ascii=False) + '\n'); f.flush()
            print(i, fam, label, len(lines), flush=True)
    with ThreadPoolExecutor(PAR) as ex: list(ex.map(run, range(done, len(jobs))))

if __name__ == '__main__':
    main(sys.argv[1], int(sys.argv[2]))
