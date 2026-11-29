"""Builds a tiny Whisper-like checkpoint twice: as safetensors and as a PyTorch zip
(torch.save format: archive/data.pkl + archive/data/<key>, entries stored), with the same
tensors, so HfWhisperToGgmlTest can check both readers give identical output.
PyTorch itself is not needed: the pickle uses the same globals torch writes."""
import collections, json, pickle, struct, sys, types, zipfile, random

# Stand-ins for the torch globals that appear in a real checkpoint's pickle.
torch = types.ModuleType("torch"); utils = types.ModuleType("torch._utils")
sys.modules["torch"] = torch; sys.modules["torch._utils"] = utils
class FloatStorage: pass
class HalfStorage: pass
FloatStorage.__module__ = HalfStorage.__module__ = "torch"
torch.FloatStorage, torch.HalfStorage = FloatStorage, HalfStorage
def _rebuild_tensor_v2(*a): pass
_rebuild_tensor_v2.__module__ = "torch._utils"; utils._rebuild_tensor_v2 = _rebuild_tensor_v2

class Storage:
    def __init__(self, key, kind, values): self.key, self.kind, self.values = key, kind, values
class Tensor:
    def __init__(self, storage, offset, shape): self.storage, self.offset, self.shape = storage, offset, shape
    def __reduce__(self):
        stride, s = [], 1
        for d in reversed(self.shape): stride.insert(0, s); s *= d
        return (_rebuild_tensor_v2, (self.storage, self.offset, tuple(self.shape), tuple(stride), False, collections.OrderedDict()))

class Pickler(pickle.Pickler):
    def persistent_id(self, obj):
        if isinstance(obj, Storage):
            return ("storage", obj.kind, obj.key, "cpu", len(obj.values))
        return None

random.seed(7)
def vals(n): return [round(random.uniform(-2, 2), 4) for _ in range(n)]
def numel(shape):
    n = 1
    for d in shape: n *= d
    return n

# Two tensors share storage "0" (with an offset); embed_tokens and proj_out are tied (same storage).
s0 = Storage("0", FloatStorage, vals(4 * 2 * 3 + 4))
s1 = Storage("1", HalfStorage, vals(4 * 4))
s2 = Storage("2", FloatStorage, vals(5 * 4))
s3 = Storage("3", FloatStorage, vals(6 * 4))
sd = collections.OrderedDict()
sd["model.encoder.conv1.weight"] = Tensor(s0, 0, [4, 2, 3])
sd["model.encoder.conv1.bias"] = Tensor(s0, 24, [4])
sd["model.encoder.layers.0.self_attn.q_proj.weight"] = Tensor(s1, 0, [4, 4])
sd["model.decoder.embed_tokens.weight"] = Tensor(s2, 0, [5, 4])
sd["model.decoder.embed_positions.weight"] = Tensor(s3, 0, [6, 4])
sd["proj_out.weight"] = Tensor(s2, 0, [5, 4])

def raw(storage):
    fmt = "<%d%s" % (len(storage.values), "f" if storage.kind is FloatStorage else "e")
    return struct.pack(fmt, *storage.values)

import io
buf = io.BytesIO(); Pickler(buf, protocol=2).dump(sd)
with zipfile.ZipFile("pytorch_model.bin", "w", zipfile.ZIP_STORED) as z:
    z.writestr("archive/data.pkl", buf.getvalue())
    for s in (s0, s1, s2, s3): z.writestr("archive/data/" + s.key, raw(s))
    z.writestr("archive/version", "3\n")

# Same tensors as safetensors, in the same order (the tied proj_out is stored as its own copy).
header, blobs, off = {}, [], 0
for name, t in sd.items():
    size = 4 if t.storage.kind is FloatStorage else 2
    data = raw(t.storage)[t.offset * size:(t.offset + numel(t.shape)) * size]
    header[name] = {"dtype": "F32" if size == 4 else "F16", "shape": t.shape, "data_offsets": [off, off + len(data)]}
    blobs.append(data); off += len(data)
h = json.dumps(header).encode()
with open("model.safetensors", "wb") as f:
    f.write(struct.pack("<Q", len(h))); f.write(h); f.write(b"".join(blobs))

json.dump({"vocab_size": 5, "max_source_positions": 6, "d_model": 4, "encoder_attention_heads": 1, "encoder_layers": 1,
           "decoder_attention_heads": 1, "decoder_layers": 1, "num_mel_bins": 80, "max_length": 6}, open("config.json", "w"))
json.dump({"a": 0, "b": 1, "c": 2, "d": 3, "e": 4}, open("vocab.json", "w"))
print("ok")
