# OnTumMai — licences and attributions

OnTumMai is free software, licensed under the **GNU General Public License v3.0**
(see [LICENSE](LICENSE)), including the additional Section 7 terms that apply to the
code derived from ShizuCallRecorder.

## Derived code

The live call-audio helper in `app/src/main/java/com/scamsense/app/livecall/shell/`
is adapted from **CallVault** (https://github.com/madkongo/CallVault), which is a fork of
**ShizuCallRecorder** (https://github.com/kitsumed/ShizuCallRecorder),
Copyright (C) kitsumed (Med). This is a modified version, not endorsed by or affiliated
with either project.

> This software is a fork of ShizuCallRecorder, available at https://github.com/kitsumed/ShizuCallRecorder.

OnTumMai uses its own name, package id (`com.scamsense.app`) and branding, and does not
use the names or logos of those projects for publicity.

## Third-party components

| Component | Licence | Use |
|---|---|---|
| [whisper.cpp](https://github.com/ggml-org/whisper.cpp) v1.9.3 (`third_party/whisper.cpp`) | MIT | On-device speech-to-text |
| Whisper model weights (downloaded at runtime from Hugging Face) | MIT (OpenAI Whisper) | Thai speech recognition |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) v1.12.20 (`app/libs/sherpa-onnx-1.12.20-arm.aar`, upstream AAR trimmed to ARM ABIs) | Apache-2.0 | Thai Zipformer speech-to-text ("เร็วมาก") |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) (inside the sherpa-onnx AAR) | MIT | Runs the Zipformer model |
| Thai Zipformer model (k2-fsa icefall, GigaSpeech2 Thai; downloaded at runtime from the sherpa-onnx GitHub release) | see the model card / GigaSpeech2 terms | Thai speech recognition |
| `app/src/main/assets/zipformer/bpe.vocab` (pieces exported from the Thai Zipformer's bpe.model) | as the model | Encodes the scam hotwords |
| [Apache Commons Compress](https://commons.apache.org/proper/commons-compress/) 1.21 | Apache-2.0 | Reads the model archive (.tar.bz2) |
| [Shizuku API](https://github.com/RikkaApps/Shizuku-API) | Apache-2.0 | Shell-privilege helper process |
| [IBM Plex Sans Thai](https://github.com/IBM/plex) | SIL OFL 1.1 (`licenses/`) | App font |
| AndroidX / Jetpack Compose, Kotlin, Ktor, kotlinx.serialization | Apache-2.0 | App & server |
| sqlite-jdbc | Apache-2.0 | Server storage |


## Built-in mode (no Shizuku app) — `libadb/`
Vendored unmodified in the separate `:libadb` module; licence texts in `libadb/licenses/`.
- **libadb-android** by Muntashir Al-Islam — https://github.com/MuntashirAkon/libadb-android (commit c849886).
  Licensed GPL-3.0-or-later OR Apache-2.0 (used here under GPL-3.0-or-later); some files additionally BSD-3-Clause or MIT.
- **spake2-java** (pure-Java module) by Muntashir Al-Islam — https://github.com/MuntashirAkon/spake2-java (commit c24e0aa). LGPL-3.0.
- **Conscrypt** (org.conscrypt:conscrypt-android) — Apache-2.0.
- **Bouncy Castle** (bcprov / bcpkix) — MIT-style Bouncy Castle licence.
