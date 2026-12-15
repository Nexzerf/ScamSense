import onnx, os, sys
from onnxruntime.quantization import quantize_dynamic, QuantType
src, out = sys.argv[1], sys.argv[2]
names = [n.name for n in onnx.load(src, load_external_data=False).graph.node if n.op_type in ('MatMul', 'Gemm')]
# The call branch's feed-forward output layers stay fp32: int8 there moved call scores by 0.11 on average.
ex = [n for n in names if 'call_head' in n or ('call_top' in n and n.endswith('/output/dense/MatMul') and 'attention' not in n)]
# SMS_FP32=1: the SMS branch's head and the output dense layers of its top 4 layers (attention and feed-forward)
# stay fp32 too (from message-ai-v7: in int8 its retrained top layers moved scores by up to 0.9 on real SMS).
if os.environ.get('SMS_FP32') == '1':
    ex += [n for n in names if 'sms_head' in n or ('sms_top' in n and n.endswith('/output/dense/MatMul'))]
print('fp32 nodes', ex)
quantize_dynamic(src, out, weight_type=QuantType.QInt8, per_channel=True, reduce_range=True, nodes_to_exclude=ex)
p = onnx.load(out)
used = {n.domain for n in p.graph.node}
keep = [o for o in p.opset_import if o.domain in used or o.domain == '']
del p.opset_import[:]; p.opset_import.extend(keep)
p.ir_version = 8
onnx.save(p, out)
print('opset', [(o.domain, o.version) for o in p.opset_import], 'ir', p.ir_version)
