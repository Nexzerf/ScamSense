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

Runs on Render at <https://ontummai-check.onrender.com>: free web service `ontummai-check`,
Singapore, Docker (`./check-api/Dockerfile`, context `./check-api`), branch
`claude/youthful-heisenberg-2futus`, env `ALLOWED_ORIGINS` and `RATE_PER_MINUTE`, and optionally
`URLHAUS_AUTH_KEY` (free abuse.ch key: the URLhaus list is then downloaded every hour; never put it in git).
Domain age is looked up from the registries' RDAP services (only the domain name is sent); `DOMAIN_AGE=off` turns it off.
With `CF_ACCOUNT_ID` and `CF_URLSCAN_TOKEN` (Cloudflare Custom Token, Account > URL Scanner > Edit), a visitor can ask
for the page to be opened by Cloudflare's URL Scanner (public scan, query string cut): `POST /check/url/scan`.
The page is opened as a Thai visitor's Android phone in the chat app the link came from (`{"url","from"}`,
from = `line` (default) | `telegram` | `messenger` | `android`): that app's in-app browser user agent, its
referer (Messenger's link shim) and `Accept-Language: th-TH`, since scam and gambling sites often show their real
page only to such visitors.
With `SAFE_BROWSING_KEY` (Google Cloud API key restricted to the Safe Browsing API; free, non-commercial use) each link
is also looked up in Google Safe Browsing v5 by hash prefix: only 4-byte SHA-256 prefixes of the link's
host/path expressions are sent, never the link; full hashes are matched here and cached for Google's cache time.
Auto-deploy is off so website commits don't rebuild it: after changing `check-api/`, deploy it
from the Render dashboard (Manual Deploy). The same Dockerfile also runs as a Hugging Face Docker Space.

The server behind <https://ontummai.pncs.space/check/>. Paste a message there and it is checked
here by the same engine as the Android app v1.47.0: the app's rules (keywords, known scam
patterns, links, phone numbers) together with its AI message model (message-ai-v7).

```
POST /check          {"text": "..."}   ->  level (safe | suspicious | dangerous), score 0-100, reasons, advice (unchanged)
POST /check/message  {"text": "..."}   ->  as /check for a message, plus each link in it checked as below
POST /check/url      {"url": "...", "inspect": false}  ->  verdict, the real host, evidence, what was checked
POST /check/phone    {"text": "..."}   ->  as /check for a phone number
GET  /health
```

The link check never opens a link and does not use the AI model: see [URL-CHECK.md](URL-CHECK.md)
(sources, threat lists and their terms, what is disabled and why). The model is optional: without it
the server still checks links and numbers, and messages by the rules alone (`/health` says `model: missing`).

Privacy: a message is checked in memory and answered. It is not written to disk or to the log.
Only the website's own origin may call it from a browser, at most 20 checks a minute per visitor.

The result is advice, not a guarantee. If in doubt, call the bank on the number printed on your
card, or 1441 (Thai anti-online-scam hotline).

Source: `check-api/` in <https://github.com/nexzerf/scamsense>, built from the engine at commit
`88e9807` (app v1.47.0). Code licence: GPL-3.0.

The AI model (message-ai-v7) is fine-tuned from WangchanBERTa. Its licence is CC BY-SA 4.0,
for education and non-commercial research only, because of its training data: some sets are
non-commercial (NexVision Lab asks for written permission before commercial use or production
deployment; the AntiFakeNews scam set is CC BY-NC) and some state no licence.
This Space is a free, non-commercial service of a student project. Details and credits:
`models/message-ai-v7/README.md` in the repository.
