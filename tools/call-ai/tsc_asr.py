"""Transcribe the Thai Scam Call Dataset (Ingkapat J., CC BY 4.0,
https://huggingface.co/datasets/Paam1/ThaiScamCall) with the app's Zipformer, after a phone-line
band-pass, so training text has the app's own recognition errors. Label from the file name.
usage: tsc_asr.py mp3_full.zip out.jsonl shard nshards"""
import sys, json, zipfile, subprocess, os, re, numpy as np, sherpa_onnx
S = os.environ.get('CALL_AI_WORK', '.')
M = S + '/sherpa/model/sherpa-onnx-zipformer-thai-2024-06-20'
src, dst, shard, nsh = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
rec = sherpa_onnx.OfflineRecognizer.from_transducer(
    encoder=f'{M}/encoder-epoch-12-avg-5.int8.onnx', decoder=f'{M}/decoder-epoch-12-avg-5.int8.onnx',
    joiner=f'{M}/joiner-epoch-12-avg-5.int8.onnx', tokens=f'{M}/tokens.txt', num_threads=1, decoding_method='greedy_search')
def phone(x):
    from numpy.fft import rfft, irfft, rfftfreq
    f = rfftfreq(len(x), 1 / 16000); X = rfft(x); X[(f < 300) | (f > 3400)] = 0
    return irfft(X, len(x)).astype(np.float32)
done = set()
if os.path.exists(dst):
    for l in open(dst, encoding='utf-8'): done.add(json.loads(l)['id'])
z = zipfile.ZipFile(src); out = open(dst, 'a', encoding='utf-8')
names = sorted(n for n in z.namelist() if n.endswith('.mp3'))
for k, n in enumerate(names):
    m = re.search(r'conv_(\d+)_label([01])\.mp3$', n)
    if not m or int(m.group(1)) % nsh != shard or m.group(1) in done: continue
    pcm = subprocess.run(['ffmpeg', '-v', 'error', '-i', '-', '-f', 's16le', '-ac', '1', '-ar', '16000', '-'],
                         input=z.read(n), capture_output=True).stdout
    x = np.frombuffer(pcm, dtype=np.int16).astype(np.float32) / 32768
    if len(x) < 1600: continue
    # Decode in ~20 s pieces, as the app hears a call in turns, not one long block.
    texts = []
    for a in range(0, len(x), 16000 * 20):
        if len(x[a:a + 16000 * 20]) < 8000: continue  # a tail under half a second
        s = rec.create_stream(); s.accept_waveform(16000, phone(x[a:a + 16000 * 20])); rec.decode_stream(s)
        if s.result.text.strip(): texts.append(s.result.text.strip())
    out.write(json.dumps({'id': m.group(1), 'label': int(m.group(2)), 'sec': round(len(x) / 16000, 1), 'asr': texts}, ensure_ascii=False) + '\n'); out.flush()
