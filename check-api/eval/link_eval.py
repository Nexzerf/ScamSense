"""
Accuracy of the link checker (check-api /check/url, and the page scan) on real, labelled links.

  scam      OpenPhish community feed (phishing URLs reported in the last hours; not a list the
            checker uses, so it is not graded on its own data), one URL per host
  gambling  blocklistproject gambling list, random sample of domains (front page)
  normal    Tranco top-1M list (research ranking of popular sites): random from ranks 1-1000,
            1001-100000, and .th domains anywhere in the list (front page)

  python3 -I link_eval.py build RAW_DIR OUT_DIR      sample the set (seed 2026) -> OUT_DIR/set.jsonl
  python3 -I link_eval.py check OUT_DIR              POST /check/url for each, paced -> checks.jsonl
  python3 -I link_eval.py scan OUT_DIR N [M]         open N scam/gambling and M per normal group -> scans.jsonl
  python3 -I link_eval.py report OUT_DIR             aggregate table (Markdown)

The raw lists and per-link results stay out of git; only the aggregates are reported.
"""
import json, os, random, ssl, sys, time, urllib.error, urllib.parse, urllib.request
from collections import Counter

API = "https://ontummai-check.onrender.com"
CA = "/root/.ccr/ca-bundle.crt"
CTX = ssl.create_default_context(cafile=CA) if os.path.exists(CA) else ssl.create_default_context()
HEADERS = {"Content-Type": "application/json", "Origin": "https://ontummai.pncs.space", "User-Agent": "ontummai-link-eval/1"}


def post(path, body, timeout=90):
    req = urllib.request.Request(API + path, data=json.dumps(body).encode(), headers=HEADERS, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=timeout, context=CTX) as r:
            return r.status, json.load(r)
    except urllib.error.HTTPError as e:
        return e.code, None
    except Exception:
        return 0, None


def get(path, timeout=60):
    req = urllib.request.Request(API + path, headers=HEADERS)
    try:
        with urllib.request.urlopen(req, timeout=timeout, context=CTX) as r:
            return r.status, json.load(r)
    except urllib.error.HTTPError as e:
        return e.code, None
    except Exception:
        return 0, None


def build(raw, out):
    rnd = random.Random(2026)
    items = []
    seen = set()
    for line in open(os.path.join(raw, "openphish.txt"), encoding="utf-8", errors="replace"):
        u = line.strip()
        host = urllib.parse.urlsplit(u).hostname
        if not u or not host or host in seen:
            continue
        seen.add(host)
        items.append({"label": "bad", "group": "scam", "url": u})
    gam = [l.split()[1] for l in open(os.path.join(raw, "gambling.txt"), encoding="utf-8", errors="replace")
           if l.startswith("0.0.0.0 ") and len(l.split()) == 2]
    for d in rnd.sample(gam, 80):
        items.append({"label": "bad", "group": "gambling", "url": f"https://{d}/"})
    top = [l.strip().split(",", 1)[1] for l in open(os.path.join(raw, "top-1m.csv"), encoding="utf-8") if "," in l]
    for group, pool, n in [("normal-top1k", top[:1000], 100), ("normal-1k-100k", top[1000:100000], 100),
                           ("normal-th", [d for d in top if d.endswith(".th")], 100)]:
        for d in rnd.sample(pool, n):
            items.append({"label": "good", "group": group, "url": f"https://{d}/"})
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "set.jsonl"), "w", encoding="utf-8") as f:
        for it in items:
            f.write(json.dumps(it, ensure_ascii=False) + "\n")
    print(Counter(i["group"] for i in items))


def load(path):
    return [json.loads(l) for l in open(path, encoding="utf-8")] if os.path.exists(path) else []


def check(out):
    items = load(os.path.join(out, "set.jsonl"))
    path = os.path.join(out, "checks.jsonl")
    done = {r["url"] for r in load(path)}
    with open(path, "a", encoding="utf-8") as f:
        for i, it in enumerate(items):
            if it["url"] in done:
                continue
            for attempt in range(6):
                status, body = post("/check/url", {"url": it["url"]})
                if status == 429:
                    time.sleep(30); continue
                if status == 0 and attempt < 5:
                    time.sleep(10); continue
                break
            rec = dict(it, status=status)
            if body:
                rec.update(verdict=body.get("verdict"), checks=body.get("checks"),
                           codes=[e.get("code") for e in body.get("evidence", []) if e.get("kind") == "risk"],
                           info=[e.get("code") for e in body.get("evidence", []) if e.get("kind") == "info"],
                           ageDays=(body.get("domain") or {}).get("ageDays"),
                           official=bool(body.get("officialOwner")),
                           scanUrl=body.get("scanUrl"))
            f.write(json.dumps(rec, ensure_ascii=False) + "\n"); f.flush()
            if i % 25 == 0:
                print(i, it["group"], status, rec.get("verdict"), flush=True)
            time.sleep(3.3)


ORDER = {"scam": 0, "gambling": 1}


def scan(out, n, n_normal=None):
    """Open N links per group on the scanner (as LINE on Android), only those the checker did not already call dangerous.
    Scam links first; normal groups get n_normal (default N)."""
    checks = load(os.path.join(out, "checks.jsonl"))
    path = os.path.join(out, "scans.jsonl")
    done = {r["url"] for r in load(path)}
    rnd = random.Random(7)
    by = {}
    for r in checks:
        if r.get("verdict") and r["verdict"] != "dangerous" and not r.get("official"):
            by.setdefault(r["group"], []).append(r)
    picks = []
    for g in sorted(by, key=lambda g: (ORDER.get(g, 2), g)):
        k = n if g in ORDER or n_normal is None else n_normal
        picks += rnd.sample(by[g], min(k, len(by[g])))
    with open(path, "a", encoding="utf-8") as f:
        for r in picks:
            if r["url"] in done:
                continue
            target = r.get("scanUrl") or r["url"]
            for _ in range(8):
                status, body = post("/check/url/scan", {"url": target, "from": "line"})
                if status == 429:
                    time.sleep(15); continue
                break
            rec = {"url": r["url"], "group": r["group"], "label": r["label"], "verdict": r.get("verdict"), "submit": status}
            if body and body.get("scan"):
                sid, t0 = body["scan"], time.time()
                time.sleep(12)
                res = None
                while time.time() - t0 < 180:
                    st, res = get(f"/check/url/scan/{sid}")
                    if st == 200 and res and res.get("status") != "pending":
                        break
                    time.sleep(8)
                if res:
                    rec.update(scanStatus=res.get("status"), malicious=res.get("malicious"), gambling=res.get("gambling"),
                               content=res.get("content"), phishing=bool(res.get("phishing")),
                               scan=sid, title=res.get("title"), finalUrl=res.get("finalUrl"), impersonates=res.get("impersonates"),
                               takenDown=res.get("takenDown"), reused=bool(res.get("reused")),
                               categories=res.get("siteCategories", [])[:5], errors=res.get("errors", [])[:2])
            f.write(json.dumps(rec, ensure_ascii=False) + "\n"); f.flush()
            print(r["group"], status, rec.get("scanStatus"), rec.get("malicious"), rec.get("gambling"), rec.get("content"), flush=True)
            time.sleep(11)


def pct(a, b):
    return f"{a}/{b} ({100 * a / b:.0f}%)" if b else "-"


def report(out):
    checks = [r for r in load(os.path.join(out, "checks.jsonl")) if r.get("verdict")]
    lines = ["| group | links | dangerous | suspicious | unknown | no known risk | flagged (dangerous or suspicious) |",
             "|---|---|---|---|---|---|---|"]
    for g in ["scam", "gambling", "normal-top1k", "normal-1k-100k", "normal-th"]:
        rs = [r for r in checks if r["group"] == g]
        c = Counter(r["verdict"] for r in rs)
        n = len(rs)
        lines.append(f"| {g} | {n} | {c['dangerous']} | {c['suspicious']} | {c['unknown']} | {c['no_known_risk']} | "
                     f"{pct(c['dangerous'] + c['suspicious'], n)} |")
    print("\n".join(lines))
    print("\nrisk evidence (links with it):")
    for g in ["scam", "gambling", "normal-top1k", "normal-1k-100k", "normal-th"]:
        rs = [r for r in checks if r["group"] == g]
        cc = Counter(c for r in rs for c in set(r.get("codes", [])))
        print(f"  {g}: " + ", ".join(f"{k} {v}" for k, v in cc.most_common(8)))
    print("\ndomain age known / under 30 days:")
    for g in ["scam", "gambling", "normal-top1k", "normal-1k-100k", "normal-th"]:
        rs = [r for r in checks if r["group"] == g]
        known = [r for r in rs if r.get("ageDays") is not None]
        print(f"  {g}: known {len(known)}/{len(rs)}, <30d {sum(1 for r in known if r['ageDays'] < 30)}")
    scans = load(os.path.join(out, "scans.jsonl"))
    if scans:
        print("\npage scans (links the checker had not called dangerous):")
        print("| group | scanned | page done | page bad (malicious/phishing/gambling) | blank page | failed/refused |")
        print("|---|---|---|---|---|---|")
        for g in ["scam", "gambling", "normal-top1k", "normal-1k-100k", "normal-th"]:
            rs = [r for r in scans if r["group"] == g]
            if not rs:
                continue
            done = [r for r in rs if r.get("scanStatus") == "done"]
            bad = [r for r in done if r.get("malicious") or r.get("phishing") or r.get("gambling")]
            empty = [r for r in done if r.get("content") == "empty" and r not in bad]
            print(f"| {g} | {len(rs)} | {len(done)} | {pct(len(bad), len(done))} | {len(empty)} | {len(rs) - len(done)} |")


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "build": build(sys.argv[2], sys.argv[3])
    elif cmd == "check": check(sys.argv[2])
    elif cmd == "scan": scan(sys.argv[2], int(sys.argv[3]), int(sys.argv[4]) if len(sys.argv) > 4 else None)
    elif cmd == "report": report(sys.argv[2])
