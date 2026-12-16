"""Store the fp32 weights that qfinal.py kept out of int8 as fp16 in the file, with a Cast back to fp32.
ONNX Runtime folds the Casts when it loads the model, so it computes as before (fp32) with weights
rounded to fp16; the file shrinks by 2 bytes per kept weight.
usage: fp16w.py in.int8.onnx out.onnx"""
import sys, numpy as np, onnx
from onnx import numpy_helper, helper, TensorProto

m = onnx.load(sys.argv[1])
g = m.graph
inits = {i.name: i for i in g.initializer}
users = {}
for n in g.node:
    for x in n.input: users.setdefault(x, []).append(n)
casts, done = [], 0
for name, init in list(inits.items()):
    if init.data_type != TensorProto.FLOAT or len(init.dims) != 2 or init.dims[0] * init.dims[1] < 65536:
        continue  # only big fp32 weight matrices
    if not all(u.op_type in ('MatMul', 'Gemm') for u in users.get(name, [])):
        continue
    w = numpy_helper.to_array(init)
    g.initializer.remove(init)
    g.initializer.append(numpy_helper.from_array(w.astype(np.float16), name + '_fp16'))
    casts.append(helper.make_node('Cast', [name + '_fp16'], [name], to=TensorProto.FLOAT, name=name + '_cast'))
    done += w.size
for c in reversed(casts): g.node.insert(0, c)
onnx.save(m, sys.argv[2])
print('fp16 weights', len(casts), 'params', done)
