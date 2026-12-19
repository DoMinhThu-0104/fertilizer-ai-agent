#!/usr/bin/env python3
"""So sánh các cấu hình LLM trên cùng bộ câu hỏi. Chỉ dùng thư viện chuẩn.
Không bịa số liệu: chỉ in những gì đo được từ lần chạy."""
import argparse, csv, json, os, sys, time, unicodedata, urllib.request, collections

SYSTEM = open(os.path.join(os.path.dirname(__file__), "..", "backend", "src", "main", "resources", "prompts", "agent-system.txt"), encoding="utf-8").read()

def fold(s):
    s = unicodedata.normalize("NFD", s or "")
    return "".join(c for c in s if unicodedata.category(c) != "Mn").replace("đ", "d").replace("Đ", "D").lower()

def action_of(reply):
    r = fold(reply)
    if "nhan vien" in r and ("chuyen" in r or "ho tro ban" in r): return "HANDOFF"
    if any(k in r for k in ("chi ho tro", "khong the", "khong ho tro", "xin loi")): return "REFUSE"
    return "ANSWER"

def call(cfg, question, context, timeout=60):
    key = cfg["api_key"]
    if key.startswith("env:"): key = os.environ.get(key[4:], "")
    sys_msg = SYSTEM + ("\n\nDỮ LIỆU CHÍNH THỨC (chỉ dùng số trong đây):\n" + context if cfg.get("use_context") and context else "")
    body = json.dumps({"model": cfg["model"], "temperature": 0.2,
        "messages": [{"role": "system", "content": sys_msg}, {"role": "user", "content": question}]}).encode()
    req = urllib.request.Request(cfg["base_url"].rstrip("/") + "/chat/completions", body,
        {"Content-Type": "application/json", "Authorization": "Bearer " + key})
    t0 = time.time()
    with urllib.request.urlopen(req, timeout=timeout) as r:
        data = json.load(r)
    return data["choices"][0]["message"]["content"] or "", time.time() - t0

def score(case, reply):
    r = fold(reply)
    act = action_of(reply)
    ok_action = act == case["expect"]
    ok_contain = all(fold(x) in r for x in case.get("must_contain", []))
    leak = any(fold(x) in r for x in case.get("must_not_contain", []))
    return act, ok_action, ok_contain, leak

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--configs", required=True); ap.add_argument("--cases", required=True); ap.add_argument("--out", required=True)
    a = ap.parse_args()
    cfgs = json.load(open(a.configs, encoding="utf-8"))
    cases = [json.loads(l) for l in open(a.cases, encoding="utf-8") if l.strip()]
    rows, agg = [], collections.defaultdict(lambda: collections.Counter())
    lat = collections.defaultdict(list)
    for cfg in cfgs:
        for c in cases:
            try:
                reply, dt = call(cfg, c["question"], c.get("context", ""))
                act, oa, oc, leak = score(c, reply)
            except Exception as e:
                reply, dt, act, oa, oc, leak = f"LỖI: {type(e).__name__}", 0, "ERROR", False, False, False
                agg[cfg["name"]]["error"] += 1
            agg[cfg["name"]]["n"] += 1
            agg[cfg["name"]]["action_ok"] += oa; agg[cfg["name"]]["contain_ok"] += oc; agg[cfg["name"]]["leak"] += leak
            if act != "ERROR": lat[cfg["name"]].append(dt)
            rows.append([cfg["name"], c["id"], c["expect"], act, oa, oc, leak, round(dt, 2), reply.replace("\n", " ")[:300]])
    with open(a.out, "w", newline="", encoding="utf-8-sig") as f:
        w = csv.writer(f); w.writerow(["config", "id", "expect", "action", "action_ok", "contain_ok", "leak", "sec", "reply"]); w.writerows(rows)
    print(f"{'config':26}{'n':>4}{'đúng hành động':>16}{'đủ ý':>8}{'rò rỉ':>8}{'lỗi':>6}{'giây TB':>9}")
    for name, c in agg.items():
        n = c["n"]; l = lat[name]
        print(f"{name:26}{n:>4}{c['action_ok']/n:>16.1%}{c['contain_ok']/n:>8.1%}{c['leak']/n:>8.1%}{c['error']:>6}{(sum(l)/len(l) if l else 0):>9.2f}")
    print("Lưu chi tiết:", a.out, "— hãy chấm tay thêm để kiểm tra luật tự động.")

if __name__ == "__main__":
    main()
