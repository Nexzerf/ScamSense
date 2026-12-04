import onnx, sys
from onnxruntime.quantization import quantize_dynamic, QuantType
src, out = sys.argv[1], sys.argv[2]
names = [n.name for n in onnx.load(src, load_external_data=False).graph.node if n.op_type in ('MatMul', 'Gemm')]
# The call branch's feed-forward output layers stay fp32: int8 there moved call scores by 0.11 on average.
ex = [n for n in names if 'call_head' in n or ('call_top' in n and n.endswith('/output/dense/MatMul') and 'attention' not in n)]
print('fp32 nodes', ex)
quantize_dynamic(src, out, weight_type=QuantType.QInt8, per_channel=True, reduce_range=True, nodes_to_exclude=ex)
p = onnx.load(out)
used = {n.domain for n in p.graph.node}
keep = [o for o in p.opset_import if o.domain in used or o.domain == '']
del p.opset_import[:]; p.opset_import.extend(keep)
p.ir_version = 8
onnx.save(p, out)
print('opset', [(o.domain, o.version) for o in p.opset_import], 'ir', p.ir_version)
