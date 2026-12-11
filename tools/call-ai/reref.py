import sys, numpy as np, onnxruntime as ort, os
from tokenizers import Tokenizer
S = os.environ.get('CALL_AI_WORK', '.')  # downloaded models live here
tok = Tokenizer.from_file(S + '/clf/models/FRAMERIA_cybersense-wangchanberta/tokenizer.json'); tok.no_padding(); tok.no_truncation()
def encode(text):
    ids = tok.encode("Sender: SMS | " + text).ids
    if len(ids) > 128:
        head = tok.encode("Sender: SMS | ").ids[:-1]; ids = head + ids[-(128 - len(head)):]
    return ids, len(tok.encode("Sender: SMS | " + text).ids)
path, model = sys.argv[1], sys.argv[2]
name = sys.argv[3] if len(sys.argv) > 3 else 'message-ai-v2'  # shown in the file's header
s = ort.InferenceSession(model)
lines = open(path, encoding='utf-8').read().splitlines()
out = ["# Call-head probabilities from ONNX Runtime %s (Python) for model %s; columns: prob\ttokens\twindow" % (ort.__version__, name)]
for l in lines:
    if not l or l.startswith('#'): continue
    _, n, w = l.split('\t', 2)
    ids, total = encode(w)
    lo = s.run(['call_logits'], {'input_ids': np.array([ids], dtype=np.int64), 'attention_mask': np.ones((1, len(ids)), dtype=np.int64)})[0][0]
    p = float(np.exp(lo[1] - lo.max()) / np.exp(lo - lo.max()).sum())
    assert total == int(n), (total, n)
    out.append(f"{p:.6f}\t{n}\t{w}")
open(path, 'w', encoding='utf-8').write('\n'.join(out) + '\n'); print('rows', len(out) - 1)
