"""Build 'OnTumMai Thai Scam Call Dataset' from the parts we may redistribute (all CC BY 4.0):
  template   - dialogues from families.py (gen.py), written by this project
  pathumma   - dialogues written by Pathumma ThaiLLM 8B (Apache-2.0) from this project's scenarios
               (llm_families.py); dialogues seeded from other datasets' scenarios are left out
  handwritten- subtle call-centre scripts written for this project's dev set
  thaiscamcall - Zipformer transcripts of the Thai Scam Call Dataset audio (Ingkapat J., CC BY 4.0)
Rows from other datasets (AntiFakeNews, Callas, NexVision, ScamBench, ICFD-31k) and transcripts of
TTS audio from the NC-licensed MMS voice are not included.
usage: build_dataset.py out_dir   (run in CALL_AI_WORK)"""
import json, glob, os, re, sys, hashlib, random, csv, collections
from gen import HELD_OUT
from data3 import load_jsonl, SUSPECT_NORMAL

VERSION = '0.1.0'
TSC_CITE = 'Thai Scam Call Dataset, Ingkapat J., https://huggingface.co/datasets/Paam1/ThaiScamCall (CC BY 4.0)'

def h(s, n=10): return hashlib.sha1(s.encode()).hexdigest()[:n]
def norm(lines): return re.sub(r'[\s\.,!?…"\'“”]+', '', ''.join(lines))

def start_of(tags):
    for i, t in enumerate(tags or []):
        if t == 's': return i
    return None

def row(src, family, label, lines, split, **kw):
    r = dict(id=f'{src[:3]}-{h(src + family + norm(lines))}', source=src, family=family, label=label,
             lines=lines, scam_start=kw.pop('scam_start', None), split=split, synthetic=src != 'thaiscamcall_asr',
             text_type=kw.pop('text_type', 'written'), speakers=kw.pop('speakers', None), note=kw.pop('note', None))
    r.update(kw); return r

def split_family(family, key, val_mod=10):
    if family in HELD_OUT: return 'test'
    return 'validation' if int(h(key, 8), 16) % val_mod == 0 else 'train'

def template_rows():
    c = json.load(open('corpus.json', encoding='utf-8'))
    out = []
    for d in c['train'] + c['heldout']:
        out.append(row('template', d['family'], d['label'], d['lines'], split_family(d['family'], norm(d['lines'])),
                       scam_start=start_of(d['tags']) if d['label'] == 'scam' else None))
    return out

def handwritten_rows():
    out = []
    for d in json.load(open('devcalls.json', encoding='utf-8')):
        out.append(row('handwritten', d['family'], d['label'], d['lines'], 'test',
                       note='subtle call-centre script; whole call labelled, no start line'))
    return out

def pathumma_rows():
    from llm_families import SCAM, NORMAL
    own = set(SCAM) | set(NORMAL)
    out = []
    for d in load_jsonl(sorted(glob.glob('llm/*.jsonl'))):
        if d['family'] not in own: continue
        sp = 'test' if d['family'] in HELD_OUT else 'validation' if d['round'] % 6 == 5 else 'train'
        out.append(row('pathumma', d['family'], d['label'], d['lines'], sp, speakers=d.get('speakers'),
                       scam_start=start_of(d['tags']) if d['label'] == 'scam' else None, round=d['round']))
    return out

def tsc_rows():
    out = []
    for d in load_jsonl(sorted(glob.glob('tsc/*.jsonl'))):
        k = int(d['id']) % 5
        text = ''.join(d['asr'])
        note = 'labelled normal but asks for a one-time code or a "safe account"; likely mislabelled' \
            if d['label'] == 0 and SUSPECT_NORMAL.search(text) else None
        out.append(row('thaiscamcall_asr', 'thaiscamcall', 'scam' if d['label'] == 1 else 'normal', d['asr'],
                       'test' if k == 0 else 'validation' if k == 1 else 'train', text_type='asr', note=note,
                       source_file=f"conv_{d['id']}_label{d['label']}.mp3", audio_seconds=d['sec'],
                       attribution=TSC_CITE))
    return out

def shingles(s, n=4): return {s[i:i + n] for i in range(max(1, len(s) - n + 1))}

def dedupe(rows):
    """Drop exact duplicates (after removing spaces and punctuation) and, within one family of
    LLM-written dialogues, near duplicates (character 4-gram Jaccard >= 0.8)."""
    seen, out, exact, near = set(), [], 0, 0
    by_fam = collections.defaultdict(list)
    for r in rows:
        k = norm(r['lines'])
        if k in seen: exact += 1; continue
        seen.add(k)
        if r['source'] == 'pathumma':
            sh = shingles(k)
            if any(len(sh & o) / max(1, len(sh | o)) >= 0.8 for o in by_fam[r['family']]): near += 1; continue
            by_fam[r['family']].append(sh)
        out.append(r)
    return out, exact, near

def main(out_dir):
    rows = template_rows() + handwritten_rows() + pathumma_rows() + tsc_rows()
    n0 = len(rows); rows, exact, near = dedupe(rows)
    os.makedirs(f'{out_dir}/data', exist_ok=True)
    for sp in ('train', 'validation', 'test'):
        with open(f'{out_dir}/data/{sp}.jsonl', 'w', encoding='utf-8') as f:
            for r in rows:
                if r['split'] == sp: f.write(json.dumps({k: v for k, v in r.items() if v is not None}, ensure_ascii=False) + '\n')
    st = collections.Counter((r['source'], r['split'], r['label']) for r in rows)
    stats = dict(version=VERSION, rows=len(rows), before_dedupe=n0, exact_duplicates=exact, near_duplicates=near,
                 flagged_labels=sum(1 for r in rows if 'mislabelled' in (r.get('note') or '')),
                 by_source_split_label={'/'.join(k): v for k, v in sorted(st.items())},
                 families={s: len({r['family'] for r in rows if r['source'] == s}) for s in {r['source'] for r in rows}},
                 lines_total=sum(len(r['lines']) for r in rows))
    json.dump(stats, open(f'{out_dir}/stats.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    # A sample for native-speaker review: 10% of LLM dialogues, 2% of the rest.
    r = random.Random(1)
    sample = [x for x in rows if r.random() < (0.10 if x['source'] == 'pathumma' else 0.02)]
    with open(f'{out_dir}/review_sample.csv', 'w', encoding='utf-8-sig', newline='') as f:
        w = csv.writer(f)
        w.writerow(['id', 'source', 'family', 'label', 'scam_start', 'dialogue', 'reviewer_label (scam/normal/unsure)',
                    'natural_thai (1-5)', 'scam_start_ok (y/n/line)', 'notes'])
        for x in sample:
            w.writerow([x['id'], x['source'], x['family'], x['label'], x.get('scam_start', ''),
                        '\n'.join(f'{i}: {t}' for i, t in enumerate(x['lines'])), '', '', '', ''])
    # Dataset card with the numbers filled in.
    srcs = ['template', 'pathumma', 'handwritten', 'thaiscamcall_asr']
    tab = ['| Source | train (scam / normal) | validation | test | total |', '|---|---|---|---|---|']
    for so in srcs:
        cells = [f"{st[(so, sp, 'scam')]:,} / {st[(so, sp, 'normal')]:,}" for sp in ('train', 'validation', 'test')]
        tab.append(f"| `{so}` | " + ' | '.join(cells) + f" | {sum(v for k, v in st.items() if k[0] == so):,} |")
    tab.append(f"| **all** | | | | **{len(rows):,}** |")
    card = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'dataset_card.md'), encoding='utf-8').read()
    for k, v in dict(VERSION=VERSION, STATS_TABLE='\n'.join(tab), TPL_FAM=stats['families'].get('template', 0),
                     LLM_FAM=stats['families'].get('pathumma', 0), EXACT=exact, NEAR=near,
                     FLAGGED=stats['flagged_labels'], TSC_CITE=TSC_CITE).items():
        card = card.replace('{' + k + '}', str(v))
    open(f'{out_dir}/README.md', 'w', encoding='utf-8').write(card)
    print(json.dumps(stats, ensure_ascii=False, indent=1)); print('review sample', len(sample))

if __name__ == '__main__':
    main(sys.argv[1])
