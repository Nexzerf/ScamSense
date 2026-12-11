"""Speak each utterance with TTS, pass it through a phone line (300-3400 Hz, optional noise) and
transcribe with the app's Zipformer: realistic recognition errors for call transcripts."""
import sys, json, numpy as np, sherpa_onnx, random, os
S = os.environ.get('CALL_AI_WORK', '.')  # downloaded models live here
M = S + '/sherpa/model/sherpa-onnx-zipformer-thai-2024-06-20'
TTS = S + '/sherpa/tts/vits-mms-tha'
src, dst = sys.argv[1], sys.argv[2]
tts = sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
    vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=f'{TTS}/model.onnx', tokens=f'{TTS}/tokens.txt'), num_threads=3)))
rec = sherpa_onnx.OfflineRecognizer.from_transducer(
    encoder=f'{M}/encoder-epoch-12-avg-5.int8.onnx', decoder=f'{M}/decoder-epoch-12-avg-5.int8.onnx',
    joiner=f'{M}/joiner-epoch-12-avg-5.int8.onnx', tokens=f'{M}/tokens.txt', num_threads=3, decoding_method='greedy_search')
rng = np.random.default_rng(0)
def synth(t, speed):
    a = tts.generate(t.replace('ำ', 'ํา').replace('ๆ', ''), sid=0, speed=speed); x = np.array(a.samples, dtype=np.float32)
    if a.sample_rate != 16000: x = np.interp(np.arange(0, len(x), a.sample_rate / 16000), np.arange(len(x)), x).astype(np.float32)
    return x
def phone(x, snr):
    from numpy.fft import rfft, irfft, rfftfreq
    if snr is not None:
        n = rng.standard_normal(len(x)).astype(np.float32)
        x = x + n * np.sqrt(np.mean(x ** 2) / (np.mean(n ** 2) * 10 ** (snr / 10)))
    f = rfftfreq(len(x), 1 / 16000); X = rfft(x); X[(f < 300) | (f > 3400)] = 0
    return irfft(X, len(x)).astype(np.float32)
def transcribe(t, r):
    x = phone(synth(t, r.choice([0.9, 1.0, 1.1])), r.choice([None, None, 15, 10]))
    s = rec.create_stream(); s.accept_waveform(16000, x); rec.decode_stream(s)
    return s.result.text.strip()
items = json.load(open(src, encoding='utf-8'))
# Resumable: finished items go to <dst>.part one per line; a rerun skips them. Seeds are per item
# (TTS sampling itself is not deterministic, so runs differ slightly anyway).
part, done = dst + '.part', []
if os.path.exists(part):
    for l in open(part, encoding='utf-8'):
        try: done.append(json.loads(l))
        except ValueError: break  # line cut off by a kill
    with open(part, 'w', encoding='utf-8') as f: f.writelines(json.dumps(d, ensure_ascii=False) + '\n' for d in done)
print('resume from', len(done), flush=True)
with open(part, 'a', encoding='utf-8') as f:
    for i, it in enumerate(items[len(done):], len(done)):
        r, rng = random.Random(7_000_003 + i), np.random.default_rng(i)
        it['asr'] = [transcribe(t, r) for t in it['lines']]
        f.write(json.dumps(it, ensure_ascii=False) + '\n'); f.flush(); done.append(it)
        if i % 20 == 0: print(i, len(items), ' | '.join(it['asr'][:3]), flush=True)
json.dump(done, open(dst, 'w', encoding='utf-8'), ensure_ascii=False)
