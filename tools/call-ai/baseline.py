import sys, numpy as np, onnxruntime as ort, os
from tokenizers import Tokenizer
S = os.environ.get('CALL_AI_WORK', '.')  # downloaded models live here
tok = Tokenizer.from_file(S+'/clf/models/FRAMERIA_cybersense-wangchanberta/tokenizer.json'); tok.no_padding(); tok.no_truncation()
sess = ort.InferenceSession(S+'/clf/ai/model.int8.onnx', providers=['CPUExecutionProvider'])
def prob(text, keep='head'):
    ids = tok.encode("Sender: SMS | " + text).ids
    if len(ids) > 128:
        ids = ids[:127]+[ids[-1]] if keep=='head' else ids[:5]+ids[-(123):]
    a = np.array([ids], dtype=np.int64)
    lg = sess.run(None, {'input_ids': a, 'attention_mask': np.ones_like(a)})[0][0]
    p = np.exp(lg - lg.max()); return float((p/p.sum())[1])
calls=[l.rstrip('\n').split('\t') for l in open(os.path.dirname(__file__) + '/../../core/src/test/resources/eval/thai_call_scripts_dev.tsv',encoding='utf-8') if l.strip() and not l.startswith('#')]
for keep in ['head','tail']:
  for W in [3,6,12]:
    res=[]
    for cid,label,kind,utt in calls:
        lines=[u.strip() for u in utt.split(' | ')]
        ps=[prob(' '.join(lines[max(0,i+1-W):i+1]),keep) for i in range(len(lines))]
        first=next((i+1 for i,p in enumerate(ps) if p>=0.30),0)
        res.append((label,max(ps),first,len(lines)))
    sc=[r for r in res if r[0]=='scam']; no=[r for r in res if r[0]!='scam']
    det=[r for r in sc if r[2]]
    print(keep,'W',W,'scam detected %d/%d at %.0f%% of call | normal false %d/%d | scam max p med %.2f normal max p med %.2f'%(len(det),len(sc),100*np.mean([r[2]/r[3] for r in det]) if det else 0,sum(1 for r in no if r[2]),len(no),np.median([r[1] for r in sc]),np.median([r[1] for r in no])))
