---
title: OnTumMai message check
emoji: 🛡️
colorFrom: green
colorTo: yellow
sdk: docker
app_port: 7860
pinned: false
short_description: Checks a pasted SMS with the OnTumMai app's scam engine
---

# OnTumMai (โอนทำไม?) message check

Runs on Render (free web service, `render.yaml` at the repository root) at
<https://ontummai-check.onrender.com>. The same Dockerfile also runs as a Hugging Face Docker Space.

The server behind <https://ontummai.pncs.space/check/>. Paste a message there and it is checked
here by the same engine as the Android app v1.40.0: the app's rules (keywords, known scam
patterns, links, phone numbers) together with its AI message model (message-ai-v3-mix).

```
POST /check   {"text": "..."}   ->  level (safe | suspicious | dangerous), score 0-100, reasons, advice
GET  /health
```

Privacy: a message is checked in memory and answered. It is not written to disk or to the log.
Only the website's own origin may call it from a browser, at most 20 checks a minute per visitor.

The result is advice, not a guarantee. If in doubt, call the bank on the number printed on your
card, or 1441 (Thai anti-online-scam hotline).

Source: `check-api/` in <https://github.com/nexzerf/scamsense>, built from the engine at commit
`18b31f0` (app v1.40.0). Code licence: GPL-3.0.

The AI model (message-ai-v3-mix) is fine-tuned from WangchanBERTa. Its licence is CC BY-SA 4.0,
for education and non-commercial research only, because of its training data; one data set
(NexVision Lab) asks for written permission before commercial use or production deployment.
This Space is a free, non-commercial service of a student project. Details and credits:
`models/message-ai-v3-mix/README.md` in the repository.
