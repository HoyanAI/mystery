#!/usr/bin/env python3
"""SparkOne 依赖漏洞扫描（OSV.dev），仅依赖 Python 标准库。

输入：`mvnw dependency:list -DincludeScope=runtime -DoutputFile=...` 生成的文件。
用法见 script/security/README.md。
"""
import argparse
import concurrent.futures
import json
import re
import sys
import time
import urllib.error
import urllib.request

OSV_BATCH = "https://api.osv.dev/v1/querybatch"
OSV_VULN = "https://api.osv.dev/v1/vulns/"
CHUNK = 200
SEV_ORDER = {"CRITICAL": 4, "HIGH": 3, "MODERATE": 2, "LOW": 1, "UNKNOWN": 0}
SEV_ALIAS = {"MEDIUM": "MODERATE"}
OWN_GROUP = "org.dromara"
OWN_PREFIX = "sparkone-"


def parse_deps(path):
    """返回去重后的 [(group:artifact, version)]，跳过项目自身模块。"""
    deps = []
    seen = set()
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.split(" -- ", 1)[0].strip()
            if not line or line.startswith("The following"):
                continue
            parts = line.split(":")
            if len(parts) == 5:      # g:a:type:version:scope
                g, a, version = parts[0], parts[1], parts[3]
            elif len(parts) == 6:    # g:a:type:classifier:version:scope
                g, a, version = parts[0], parts[1], parts[4]
            else:
                continue
            if g == OWN_GROUP and a.startswith(OWN_PREFIX):
                continue
            key = (f"{g}:{a}", version)
            if key not in seen:
                seen.add(key)
                deps.append(key)
    return deps


def http_json(url, payload=None, retries=4):
    data = json.dumps(payload).encode() if payload is not None else None
    headers = {"Content-Type": "application/json"} if data else {}
    last = None
    for i in range(retries):
        try:
            req = urllib.request.Request(url, data=data, headers=headers)
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.loads(r.read().decode())
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as e:
            last = e
            time.sleep(1.5 * (i + 1))
    raise RuntimeError(f"请求失败 {url}: {last}")


def query_batch(deps):
    """返回 {(name, version): [vuln id, ...]}，处理分页。"""
    result = {d: [] for d in deps}
    pending = [(d, None) for d in deps]
    while pending:
        nxt = []
        for i in range(0, len(pending), CHUNK):
            chunk = pending[i:i + CHUNK]
            queries = []
            for (name, ver), token in chunk:
                q = {"package": {"ecosystem": "Maven", "name": name}, "version": ver}
                if token:
                    q["page_token"] = token
                queries.append(q)
            resp = http_json(OSV_BATCH, {"queries": queries})
            for (dep, _), res in zip(chunk, resp.get("results", [])):
                result[dep].extend(v["id"] for v in res.get("vulns", []))
                if res.get("next_page_token"):
                    nxt.append((dep, res["next_page_token"]))
        pending = nxt
    return result


def fetch_vulns(ids, workers=16):
    def one(i):
        return i, http_json(OSV_VULN + i)
    with concurrent.futures.ThreadPoolExecutor(max_workers=workers) as ex:
        return dict(ex.map(one, sorted(ids)))


def severity_of(v):
    s = str((v.get("database_specific") or {}).get("severity", "")).upper()
    s = SEV_ALIAS.get(s, s)
    return s if s in SEV_ORDER else "UNKNOWN"


def version_key(s):
    return [(0, int(p)) if p.isdigit() else (1, p) for p in re.split(r"[.\-_]", s) if p]


def fixed_versions(v, name):
    out = set()
    for aff in v.get("affected", []):
        pkg = aff.get("package") or {}
        if pkg.get("ecosystem") != "Maven" or pkg.get("name") != name:
            continue
        for rng in aff.get("ranges", []):
            for ev in rng.get("events", []):
                if ev.get("fixed"):
                    out.add(ev["fixed"])
    return sorted(out, key=version_key)


def group_by_alias(vulns):
    """同一组件内按别名合并（GHSA 与其 CVE 只算一条）。vulns: {id: record}"""
    parent = {i: i for i in vulns}

    def find(x):
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    alias_owner = {}
    for i, v in vulns.items():
        for a in [i] + list(v.get("aliases", [])):
            if a in alias_owner:
                parent[find(i)] = find(alias_owner[a])
            else:
                alias_owner[a] = i
    groups = {}
    for i in vulns:
        groups.setdefault(find(i), []).append(i)
    return list(groups.values())


def build_findings(deps, hits, details):
    findings = []
    for (name, ver) in deps:
        ids = sorted(set(hits.get((name, ver), [])))
        if not ids:
            continue
        recs = {i: details[i] for i in ids}
        for members in group_by_alias(recs):
            members.sort(key=lambda i: (not i.startswith("GHSA"), i))
            all_ids = set(members)
            for i in members:
                all_ids.update(recs[i].get("aliases", []))
            cves = sorted(a for a in all_ids if a.startswith("CVE-"))
            sev = max((severity_of(recs[i]) for i in members), key=SEV_ORDER.get)
            fixed = set()
            for i in members:
                fixed.update(fixed_versions(recs[i], name))
            summary = next((recs[i].get("summary") for i in members if recs[i].get("summary")), "")
            findings.append({
                "package": name, "version": ver, "id": members[0],
                "cve": ",".join(cves), "severity": sev,
                "fixed": sorted(fixed, key=version_key), "summary": summary,
                "all_ids": sorted(all_ids),
            })
    findings.sort(key=lambda f: (-SEV_ORDER[f["severity"]], f["package"], f["id"]))
    return findings


def load_allowlist(path):
    ids = set()
    if not path:
        return ids
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.split("#", 1)[0].strip()
            if line:
                ids.add(line.upper())
    return ids


def main():
    ap = argparse.ArgumentParser(description="用 OSV.dev 扫描 Maven 运行时依赖漏洞")
    ap.add_argument("deps_file", help="dependency:list 的输出文件")
    ap.add_argument("--json", metavar="OUT", help="把完整结果写入 JSON 文件")
    ap.add_argument("--fail-on", choices=["CRITICAL", "HIGH", "MODERATE", "LOW"],
                    help="存在达到该级别（含）的未豁免漏洞时返回非 0")
    ap.add_argument("--allowlist", metavar="FILE", help="豁免清单，每行一个漏洞 ID 或 CVE，# 为注释")
    args = ap.parse_args()

    deps = parse_deps(args.deps_file)
    if not deps:
        print("未解析到任何依赖", file=sys.stderr)
        return 2
    allow = load_allowlist(args.allowlist)

    hits = query_batch(deps)
    ids = {i for v in hits.values() for i in v}
    details = fetch_vulns(ids)
    findings = build_findings(deps, hits, details)
    for f in findings:
        f["allowlisted"] = any(a.upper() in allow for a in f["all_ids"])

    counts = {k: 0 for k in ("CRITICAL", "HIGH", "MODERATE", "LOW", "UNKNOWN")}
    for f in findings:
        counts[f["severity"]] += 1
    comps = {(f["package"], f["version"]) for f in findings}
    print(f"依赖 {len(deps)} 个，有漏洞组件 {len(comps)} 个，漏洞 {len(findings)} 条："
          f"严重 {counts['CRITICAL']} / 高危 {counts['HIGH']} / 中危 {counts['MODERATE']} / 低危 {counts['LOW']}"
          + (f" / 未知 {counts['UNKNOWN']}" if counts["UNKNOWN"] else ""))

    # 按组件汇总：按严重、高危、中危、低危数量降序
    rows = {}
    for f in findings:
        r = rows.setdefault((f["package"], f["version"]),
                            {"c": {k: 0 for k in counts}, "fix": set(), "allow": 0})
        r["c"][f["severity"]] += 1
        r["fix"].update(f["fixed"])
        r["allow"] += f["allowlisted"]
    order = ("CRITICAL", "HIGH", "MODERATE", "LOW", "UNKNOWN")
    ordered = sorted(rows.items(), key=lambda kv: tuple(-kv[1]["c"][k] for k in order) + kv[0])
    if ordered:
        print()
        print(f"{'组件':<58} {'严重':>4} {'高危':>4} {'中危':>4} {'低危':>4} {'豁免':>4}  修复版本候选")
        for (name, ver), r in ordered:
            fix = ", ".join(sorted(r["fix"], key=version_key)[:6])
            print(f"{name + ':' + ver:<58} {r['c']['CRITICAL']:>4} {r['c']['HIGH']:>4} "
                  f"{r['c']['MODERATE']:>4} {r['c']['LOW']:>4} {r['allow']:>4}  {fix}")

    if args.json:
        out = []
        for f in findings:
            d = {k: v for k, v in f.items() if k != "all_ids"}
            d["aliases"] = f["all_ids"]
            out.append(d)
        with open(args.json, "w", encoding="utf-8") as fh:
            json.dump({"dependencies": len(deps), "vulnerable_components": len(comps),
                       "counts": counts, "findings": out}, fh, ensure_ascii=False, indent=2)
        print(f"\n完整结果已写入 {args.json}")

    if args.fail_on:
        th = SEV_ORDER[args.fail_on]
        hit = [f for f in findings if SEV_ORDER[f["severity"]] >= th]
        bad = [f for f in hit if not f["allowlisted"]]
        if len(hit) != len(bad):
            print(f"\n已豁免 {len(hit) - len(bad)} 条（不计入失败判定）")
        if bad:
            print(f"\n失败：存在 {len(bad)} 条 {args.fail_on} 及以上的未豁免漏洞", file=sys.stderr)
            return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
