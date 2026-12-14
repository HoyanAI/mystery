#!/usr/bin/env python3
"""
百题问卷接口性能检查：10 个模块 x 10 题，计时发布、下发、读答卷、保存、提交、审核、放行、报告、汇总。
只用标准库，复用 batch_checks.py 的辅助函数；依赖应用已在 BASELINE_URL（默认 http://127.0.0.1:18084）运行，
且已跑过 upgrade_baseline.py setup（测试租户 qaiso）。数据都以 QA 开头，只写开发库。

用法：python3 script/local/perf_100q.py [--repeat N] [--limit-ms 800] [--release-ms 2000] [--max-kb 1024]
超出阈值或有请求失败时退出码为 1。
"""
import argparse
import os
import random
import statistics
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import batch_checks as bc  # noqa: E402

ub = bc.ub
data, rows = bc.data, bc.rows

MODULES, PER_MODULE = 10, 10
FAILURES = []   # 请求失败（业务码不是 200）
SAMPLES = {}    # 操作名 -> 耗时毫秒列表
SIZES = {}      # 操作名 -> 响应字节数列表


def timed(name, fn):
    """执行 fn() 返回 (状态码, 响应文本)，记录耗时；业务码不是 200 记为失败"""
    t0 = time.perf_counter()
    status, text = fn()
    SAMPLES.setdefault(name, []).append((time.perf_counter() - t0) * 1000)
    SIZES.setdefault(name, []).append(len(text.encode()))
    if ub.body_code(text) != 200:
        FAILURES.append(f"{name}: HTTP {status} {text[:160]}")
    return status, text


def build_schema():
    """返回 (schema, 访问员可答的 {题目标识: 值}, 对访问员隐藏的 CK 题标识, 试填答案, AI 附件题标识)"""
    schema, answers, hidden_ck, trial = [], {}, [], {}
    photo_key = "q_0_7"
    for m in range(MODULES):
        children = []

        def q(j, typ, title, kind, **gs):
            key = f"q_{m}_{j}"
            base = {"kind": kind, "score": 0, "weight": 1, "required": False}
            base.update(gs)
            item = {"type": typ, "field": key, "title": f"{title}{m}-{j}", "gs": base}
            children.append(item)
            return key, item

        # j0 单选必填，选“否”时跳到下一模块第一题（试填和作答都选“是”，不触发）
        key, item = q(0, "radio", "单选", "single", score=5, required=True, scoreSource="visitor")
        item["options"] = [{"label": "是", "value": "o1", "score": 5}, {"label": "否", "value": "o2", "score": 0}]
        if m < MODULES - 1:
            item["gs"]["jumps"] = {"o2": f"q_{m + 1}_0"}
        answers[key], trial[key] = "o1", "o1"
        # j1 多选必填
        key, item = q(1, "checkbox", "多选", "multi", score=5, required=True, scoreSource="visitor")
        item["options"] = [{"label": "甲", "value": "a", "score": 3}, {"label": "乙", "value": "b", "score": 2}]
        answers[key], trial[key] = ["a", "b"], ["a", "b"]
        # j2 评分必填
        key, _ = q(2, "rate", "评分", "rating", score=5, required=True, scoreSource="visitor", maxRating=5)
        answers[key], trial[key] = 4, 4
        # j3 数值必填
        key, _ = q(3, "stepper", "数值", "number", required=True, min=0, max=1000, precision=2)
        answers[key], trial[key] = 12.5, 12.5
        # j4 文本、j5 日期、j6 多行文本（均选填）
        key, _ = q(4, "input", "文本", "text")
        answers[key], trial[key] = "文本作答内容", "文本作答内容"
        key, _ = q(5, "datePicker", "日期", "date")
        answers[key], trial[key] = "2026-12-20", "2026-12-20"
        key, _ = q(6, "textarea", "多行文本", "textarea")
        answers[key], trial[key] = "多行文本作答" * 5, "多行文本作答" * 5
        # j7 附件：模块 0 为必传图片（AI 计分），1 到 4 为选填图片/录音/视频/文档，其余模块为选填单选
        if m == 0:
            key, _ = q(7, "gsAttachment", "门头照片", "image", score=5, required=True, scoreSource="ai",
                       attachmentFormats=["jpg", "png"])
            trial[key] = 3
        elif m <= 4:
            kind = {1: "image", 2: "audio", 3: "video", 4: "document"}[m]
            fmt = {1: ["jpg", "png"], 2: ["mp3"], 3: ["mp4"], 4: ["pdf"]}[m]
            q(7, "gsAttachment", "附件", kind, attachmentFormats=fmt)
        else:
            key, item = q(7, "radio", "单选二", "single")
            item["options"] = [{"label": "是", "value": "o1", "score": 0}, {"label": "否", "value": "o2", "score": 0}]
            answers[key] = "o1"
        # j8 选填评分、j9 对访问员隐藏的 CK 题（模块 0 到 4）或选填时间题
        key, _ = q(8, "rate", "选填评分", "rating", score=5, scoreSource="visitor", maxRating=5)
        answers[key] = 3
        if m <= 4:
            key, _ = q(9, "input", "内部核对项", "text", score=5, scoreSource="ck", hiddenFromVisitor=True)
            hidden_ck.append(key)
            trial[key] = {"judged": 3}
        else:
            key, _ = q(9, "timePicker", "时间", "time")
            answers[key] = "10:30"
        schema.append({"type": "gsModule", "field": f"m_{m}", "title": f"模块{m}", "children": children})
    return schema, answers, hidden_ck, trial, photo_key


def publish_questionnaire(admin, in_qa, tag, idx, schema, trial):
    """新建项目与问卷，PUT draft、试填、发布；返回 (问卷编号, 项目编号, 版本编号)。发布耗时计入“发布问卷”"""
    ub.call("POST", "/gs/project", admin, {"projectName": f"QA百题{tag}{idx}"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA百题{tag}{idx}", admin, headers=in_qa)
    pid = rows(t)[0]["projectId"]
    _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": pid, "questionnaireName": f"QA百题问卷{tag}{idx}",
                                                       "scoreMode": "pass_rate", "schema": schema}, headers=in_qa)
    qid = data(t)
    if not qid:
        sys.exit(f"创建问卷失败：{t[:300]}")
    _, t = ub.call("PUT", f"/gs/questionnaire/{qid}/draft", admin, {"schema": schema}, headers=in_qa)
    if ub.body_code(t) != 200:
        sys.exit(f"保存草稿失败：{t[:300]}")
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin, {"answers": trial}, headers=in_qa)
    if ub.body_code(t) != 200:
        sys.exit(f"试填失败：{t[:400]}")
    _, t = timed("发布问卷", lambda: ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa))
    vid = (data(t) or {}).get("versionId")
    if not vid:
        sys.exit(f"发布问卷失败：{t[:400]}")
    return qid, pid, vid


def main():
    ap = argparse.ArgumentParser(description="百题问卷接口性能检查")
    ap.add_argument("--repeat", type=int, default=5, help="每项重复次数，默认 5")
    ap.add_argument("--limit-ms", type=float, default=800, help="单次接口中位数阈值（毫秒），默认 800")
    ap.add_argument("--release-ms", type=float, default=2000, help="放行中位数阈值（毫秒），默认 2000")
    ap.add_argument("--max-kb", type=float, default=1024, help="问卷下发响应上限（KB），默认 1024")
    args = ap.parse_args()
    n = max(1, args.repeat)

    admin = ub.admin_token()
    qa = ub.find_qa_tenant(admin)
    if not qa:
        sys.exit("没有测试租户 qaiso，先运行 upgrade_baseline.py setup")
    in_qa = {"X-Tenant-Dynamic": qa["tenantId"]}
    tag = str(random.randint(100000, 999999))
    schema, answers, hidden_ck, trial, photo_key = build_schema()
    print(f"问卷：{MODULES} 模块 x {PER_MODULE} 题，访问员可答 {len(answers)} 题，隐藏 CK 题 {len(hidden_ck)} 道；重复 {n} 次")

    # 审核配置：单步（CK 一步即放行），抽检 0
    ub.call("PUT", "/gs/config", admin, {**bc.CONFIG_BASE, "auditSteps": bc.STEPS_ONE, "qcSampleRate": 0, "passLine": 60,
                                         "repeatLimitMonths": 0}, headers=in_qa)
    ub.call("POST", "/gs/review/dev/ai-mode", admin, {"mode": "ok"}, headers=in_qa)

    # 发布：重复 n 次（各自独立项目），第 1 份用于后面的轮次
    qid = pid = vid = None
    for i in range(n):
        r = publish_questionnaire(admin, in_qa, tag, i, schema, trial)
        if i == 0:
            qid, pid, vid = r

    # 轮次：n 家门店，发布后得到 n 个任务
    codes = [f"P{tag}{i}" for i in range(n)]
    for c in codes:
        ub.call("POST", "/gs/store", admin, {"storeCode": c, "storeName": f"百题门店{c}", "city": "南京", "region": "华东"}, headers=in_qa)
    _, t = ub.call("POST", "/gs/round", admin, {"projectId": pid, "roundName": f"QA百题轮{tag}", "versionId": vid,
                                               "startDate": "2026-12-15", "endDate": "2027-01-15", "admissionRequired": False}, headers=in_qa)
    rid = data(t)
    if not rid:
        sys.exit(f"建轮次失败：{t[:300]}")
    bc.upload(f"/gs/round/{rid}/stores/import", admin, "l.xlsx", bc.make_xlsx([["门店编码", "基准价"]] + [[c, "100"] for c in codes]),
              {"mode": "replace"}, in_qa)
    _, t = ub.call("POST", f"/gs/round/{rid}/publish", admin, headers=in_qa)
    if ub.body_code(t) != 200:
        sys.exit(f"发布轮次失败：{t[:300]}")
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    tasks = sorted(rows(t), key=lambda x: x["storeCode"])
    if len(tasks) < n:
        sys.exit(f"任务数 {len(tasks)} 少于 {n}")

    _, token, vid_ = bc.verified_visitor(admin)
    visible_keys = list(answers)
    for task in tasks[:n]:
        tid = task["taskId"]
        ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tid, "visitorIds": [vid_]}, headers=in_qa)
        _, t = bc.vcall("GET", "/gs/m/invitations", token)
        inv = [i for i in (data(t) or []) if str(i.get("taskId")) == str(tid) and i["status"] == "sent"]
        if not inv:
            sys.exit(f"任务 {tid} 没有收到邀请（同一访问员可能有在手任务上限）：{t[:200]}")
        bc.vcall("POST", f"/gs/m/invitations/{inv[0]['invitationId']}/accept", token)
        ub.call("POST", f"/gs/dispatch/invitations/{inv[0]['invitationId']}/select", admin, headers=in_qa)

        _, t = timed("访问员下发问卷", lambda: bc.vcall("GET", f"/gs/m/tasks/{tid}/questionnaire", token))
        qs = (data(t) or {}).get("questions", [])
        if len(qs) != len(answers) + 5:   # 可答题 + 5 道附件题（不在 answers 里）；5 道隐藏题已删
            FAILURES.append(f"下发题数 {len(qs)}，预期 {len(answers) + 5}（隐藏题应已删除）")
        timed("读答卷", lambda: bc.vcall("GET", f"/gs/m/tasks/{tid}/sheet", token))

        def put(items):
            ts = int(time.time() * 1000)
            return bc.vcall("PUT", f"/gs/m/tasks/{tid}/answers", token,
                            {"items": [{"questionKey": k, "value": v, "clientTime": ts} for k, v in items.items()]})

        timed("逐题保存（1 题）", lambda: put({"q_0_0": "o1"}))
        # 批量：90 道可答题加 5 道隐藏题一次提交（隐藏题服务端会拒绝并列出，也计入耗时）
        batch = dict(answers)
        for k in hidden_ck:
            batch[k] = "越权写隐藏题"
        time.sleep(0.01)
        _, t = timed("批量保存（全部题）", lambda: put(batch))
        saved = len((data(t) or {}).get("saved") or [])
        if saved < len(answers) - 1:
            FAILURES.append(f"批量保存只保存了 {saved} 题：{t[:200]}")
        aid, t = bc.upload_attachment(token, tid, photo_key, "door.png", bc.PNG_HEAD + os.urandom(300))
        if not aid:
            FAILURES.append(f"附件上传失败：{t[:160]}")
        _, t = timed("提交（含跳转与必填复算）", lambda: bc.vcall("POST", f"/gs/m/tasks/{tid}/submit", token))

        for _ in range(40):   # 等 AI 判定（dev 模拟）完成，不计时
            _, t = ub.call("GET", f"/gs/review/tasks/{tid}", admin, headers=in_qa)
            q = next((x for x in (data(t) or {}).get("questions", []) if x.get("questionKey") == photo_key), {})
            if (q.get("ai") or {}).get("status") == "ok":
                break
            time.sleep(0.5)
        timed("审核详情", lambda: ub.call("GET", f"/gs/review/tasks/{tid}", admin, headers=in_qa))
        timed("CK 判定保存", lambda: ub.call("PUT", f"/gs/review/tasks/{tid}/judgements", admin,
                                             {"step": "ck", "items": [{"questionKey": k, "judged": 3} for k in hidden_ck]}, headers=in_qa))
        timed("放行", lambda: ub.call("POST", f"/gs/review/tasks/{tid}/pass", admin, {"step": "ck"}, headers=in_qa))
        timed("报告详情", lambda: ub.call("GET", f"/gs/report/tasks/{tid}", admin, headers=in_qa))
    for _ in range(n):
        timed("汇总", lambda: ub.call("GET", f"/gs/report/summary?roundId={rid}", admin, headers=in_qa))

    # 汇总输出
    print(f"\n{'操作':<26}{'次数':>4}{'中位(ms)':>10}{'最大(ms)':>10}{'阈值(ms)':>10}  结果")
    over = []
    for name, ms in SAMPLES.items():
        med, mx = statistics.median(ms), max(ms)
        limit = args.release_ms if name == "放行" else args.limit_ms
        bad = med > limit
        if bad:
            over.append(name)
        print(f"{name:<24}{len(ms):>4}{med:>10.0f}{mx:>10.0f}{limit:>10.0f}  {'超出' if bad else '通过'}")
    sizes = SIZES.get("访问员下发问卷", [0])
    kb = max(sizes) / 1024
    size_bad = kb > args.max_kb
    print(f"\n问卷下发响应大小：最大 {kb:.1f} KB（阈值 {args.max_kb:.0f} KB）  {'超出' if size_bad else '通过'}")
    if size_bad:
        over.append("问卷下发响应大小")
    if FAILURES:
        print(f"\n请求失败 {len(FAILURES)} 处：")
        for f in FAILURES[:20]:
            print("  - " + f)
    if over or FAILURES:
        print("\n结论：未通过" + (f"，超出：{'、'.join(over)}" if over else ""))
        sys.exit(1)
    print("\n结论：全部在阈值内")


if __name__ == "__main__":
    main()
