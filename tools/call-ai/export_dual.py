"""One ONNX file, two scores: the original SMS head (unchanged weights) and the call-transcript head
that shares the frozen lower layers. Output 'logits' = SMS (as v1), 'call_logits' = call."""
import sys, json, torch, onnx, numpy as np, os
from transformers import AutoModelForSequenceClassification
S = os.environ.get('CALL_AI_WORK', '.')  # downloaded models live here
BASE = S + '/clf/models/FRAMERIA_cybersense-wangchanberta'
call_dir, out, shared = sys.argv[1], sys.argv[2], int(sys.argv[3])

# SMS_DIR: a retrained SMS branch (train_sms.py); default is the original model.
sms = AutoModelForSequenceClassification.from_pretrained(os.environ.get('SMS_DIR', BASE)).eval()
call = AutoModelForSequenceClassification.from_pretrained(call_dir).eval()
# The shared part must be identical (it was frozen while training).
for a, b in zip(list(sms.roberta.embeddings.parameters()) + [p for l in sms.roberta.encoder.layer[:shared] for p in l.parameters()],
                list(call.roberta.embeddings.parameters()) + [p for l in call.roberta.encoder.layer[:shared] for p in l.parameters()]):
    assert torch.equal(a, b), 'shared layers differ'

class Dual(torch.nn.Module):
    def __init__(self):
        super().__init__()
        self.emb = sms.roberta.embeddings
        self.trunk = torch.nn.ModuleList(sms.roberta.encoder.layer[:shared])
        self.sms_top = torch.nn.ModuleList(sms.roberta.encoder.layer[shared:]); self.sms_head = sms.classifier
        self.call_top = torch.nn.ModuleList(call.roberta.encoder.layer[shared:]); self.call_head = call.classifier
    def forward(self, input_ids, attention_mask):
        mask = (1.0 - attention_mask[:, None, None, :].to(torch.float32)) * torch.finfo(torch.float32).min
        h = self.emb(input_ids=input_ids)
        def run(layers, x):
            for l in layers:
                o = l(x, attention_mask=mask)
                x = o[0] if isinstance(o, tuple) else o
            return x
        h = run(self.trunk, h)
        a = run(self.sms_top, h)
        b = run(self.call_top, h)
        return self.sms_head(a), self.call_head(b)

m = Dual().eval()
ids = torch.tensor([[0, 5, 6, 7, 8, 2, 1, 1]]); am = torch.tensor([[1, 1, 1, 1, 1, 1, 0, 0]])
with torch.no_grad():
    ref_s = sms(input_ids=ids, attention_mask=am).logits; ref_c = call(input_ids=ids, attention_mask=am).logits
    got_s, got_c = m(ids, am)
print('torch parity', (ref_s - got_s).abs().max().item(), (ref_c - got_c).abs().max().item())
torch.onnx.export(m, (ids, am), out + '/fp32.onnx', input_names=['input_ids', 'attention_mask'],
                  output_names=['logits', 'call_logits'],
                  dynamic_axes={'input_ids': {0: 'b', 1: 's'}, 'attention_mask': {0: 'b', 1: 's'}, 'logits': {0: 'b'}, 'call_logits': {0: 'b'}},
                  opset_version=17, dynamo=False)
from onnxruntime.quantization import quantize_dynamic, QuantType
from onnxruntime.quantization.shape_inference import quant_pre_process
quant_pre_process(out + '/fp32.onnx', out + '/pre.onnx', skip_symbolic_shape=True)
quantize_dynamic(out + '/pre.onnx', out + '/model.int8.onnx', weight_type=QuantType.QInt8, per_channel=True, reduce_range=True)
p = onnx.load(out + '/model.int8.onnx')
print('opset', [(o.domain, o.version) for o in p.opset_import], 'outputs', [o.name for o in p.graph.output])
