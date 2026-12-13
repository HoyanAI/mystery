#!/usr/bin/env python3
"""
Spring Boot 升级的接口基线：录接口返回快照、检查租户隔离、比对两次快照。
只用标准库。只连本机启动的应用（默认 http://127.0.0.1:18084），不直接连数据库。

用法：
  python3 script/local/upgrade_baseline.py setup              # 首次：建测试套餐和测试租户 qaiso（已存在则跳过）
  python3 script/local/upgrade_baseline.py snapshot <目录>    # 录快照并检查租户隔离，隔离失败时退出码为 1
  python3 script/local/upgrade_baseline.py compare <旧目录> <新目录>   # 逐字段比对，含字段顺序

前提：应用以 dev profile 启动，验证码关闭（--captcha.enable=false），开发环境接口加密关闭。
默认账号是基线种子的 admin/admin123（租户 000000），只用于本机开发库。
环境变量：BASELINE_URL、BASELINE_CLIENT_ID 可覆盖默认值。
"""
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

BASE = os.environ.get("BASELINE_URL", "http://127.0.0.1:18084")
CLIENT_ID = os.environ.get("BASELINE_CLIENT_ID", "e5cd7e4891bf95d1d19206ce24a7b32e")

QA_TENANT_CODE = "qaiso"
QA_COMPANY = "QA隔离测试租户"
QA_PACKAGE = "QA隔离测试套餐"
QA_ADMIN = "qaadmin"
QA_PASSWORD = "Qa@12345"
# 系统管理目录及用户、部门、岗位页面（编号见 V2__baseline_seed.sql）
QA_MENU_IDS = [1, 100, 103, 104]

# 比对时忽略的字段：每次登录或请求都会变化
VOLATILE_KEYS = {"access_token", "expire_in", "refresh_token", "refresh_expire_in",
                 "loginDate", "loginIp", "token", "uuid", "img"}

# 以超管身份录快照的接口
ADMIN_ENDPOINTS = [
    "/system/user/getInfo",
    "/system/menu/getRouters",
    "/system/user/list?pageNum=1&pageSize=50",
    "/system/user/1",
    "/system/dept/list",
    "/system/post/list?pageNum=1&pageSize=50",
    "/system/role/list?pageNum=1&pageSize=50",
    "/system/menu/list",
    "/system/dict/type/list?pageNum=1&pageSize=50",
    "/system/dict/data/type/sys_user_sex",
    "/system/config/list?pageNum=1&pageSize=50",
    "/system/notice/list?pageNum=1&pageSize=50",
    "/system/tenant/list?pageNum=1&pageSize=50",
    "/system/tenant/package/list?pageNum=1&pageSize=50",
    "/system/client/list?pageNum=1&pageSize=50",
]
# 匿名接口
ANON_ENDPOINTS = [
    ("/auth/tenant/list", {"X-Tenant-Code": "root"}),
    ("/tenant/brand", {"X-Tenant-Code": "root"}),
]
# 以测试租户管理员身份录快照的接口
TENANT_ENDPOINTS = [
    "/system/user/getInfo",
    "/system/menu/getRouters",
    "/system/user/list?pageNum=1&pageSize=50",
]


def call(method, path, token=None, body=None, headers=None):
    """返回 (HTTP 状态码, 原始响应文本)。"""
    h = {"Content-Type": "application/json", "clientid": CLIENT_ID}
    if token:
        h["Authorization"] = "Bearer " + token
    h.update(headers or {})
    data = json.dumps(body).encode() if body is not None else None
    # 路径里的中文等非 ASCII 字符统一编码；已有的分隔符和 % 编码保持不变
    path = urllib.parse.quote(path, safe="/?&=:%;[]@!$'()*+,-._~")
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=h)
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            return r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode(errors="replace")


def body_code(text):
    try:
        return json.loads(text).get("code")
    except (ValueError, AttributeError):
        return None


def login(username, password, tenant_id=None, tenant_code=None):
    body = {"clientId": CLIENT_ID, "grantType": "password", "username": username, "password": password}
    headers = {}
    if tenant_id:
        body["tenantId"] = tenant_id
    if tenant_code:
        body["tenantCode"] = tenant_code
        headers["X-Tenant-Code"] = tenant_code
    status, text = call("POST", "/auth/login", body=body, headers=headers)
    d = json.loads(text)
    if d.get("code") != 200:
        sys.exit(f"登录失败 {username}: HTTP {status} {text[:300]}")
    return d["data"]["access_token"]


def admin_token():
    return login("admin", "admin123", tenant_id="000000")


def find_qa_tenant(token):
    _, text = call("GET", f"/system/tenant/list?pageNum=1&pageSize=50&tenantCode={QA_TENANT_CODE}", token)
    for row in json.loads(text).get("rows", []):
        if row.get("tenantCode") == QA_TENANT_CODE:
            return row
    return None


def setup():
    token = admin_token()
    if find_qa_tenant(token):
        print(f"测试租户 {QA_TENANT_CODE} 已存在，跳过")
        return
    _, text = call("GET", f"/system/tenant/package/list?pageNum=1&pageSize=50&packageName={urllib.parse.quote(QA_PACKAGE)}", token)
    rows = [r for r in json.loads(text).get("rows", []) if r.get("packageName") == QA_PACKAGE]
    if not rows:
        status, text = call("POST", "/system/tenant/package", token,
                            {"packageName": QA_PACKAGE, "menuIds": QA_MENU_IDS, "menuCheckStrictly": False,
                             "remark": "Spring Boot 升级基线使用"})
        if body_code(text) != 200:
            sys.exit(f"建套餐失败: HTTP {status} {text[:300]}")
        _, text = call("GET", f"/system/tenant/package/list?pageNum=1&pageSize=50&packageName={urllib.parse.quote(QA_PACKAGE)}", token)
        rows = [r for r in json.loads(text).get("rows", []) if r.get("packageName") == QA_PACKAGE]
    package_id = rows[0]["packageId"]
    status, text = call("POST", "/system/tenant", token,
                        {"tenantCode": QA_TENANT_CODE, "companyName": QA_COMPANY, "contactUserName": "qa",
                         "contactPhone": "13800000000", "username": QA_ADMIN, "password": QA_PASSWORD,
                         "packageId": package_id, "remark": "Spring Boot 升级基线使用"})
    if body_code(text) != 200:
        sys.exit(f"建租户失败: HTTP {status} {text[:300]}")
    print(f"已建测试租户 {QA_TENANT_CODE}，管理员 {QA_ADMIN}")


def save(out, name, status, text):
    safe = name.strip("/").replace("/", "_").replace("?", "__").replace("&", "_").replace("=", "-")
    with open(os.path.join(out, safe + ".json"), "w", encoding="utf-8") as f:
        f.write(json.dumps({"status": status, "body": text}, ensure_ascii=False, indent=1))


def user_names(text):
    return {r.get("userName") for r in json.loads(text).get("rows", [])}


def snapshot(out):
    os.makedirs(out, exist_ok=True)
    root = admin_token()
    qa = find_qa_tenant(root)
    if not qa:
        sys.exit("测试租户不存在，先运行 setup")
    qa_tid = qa["tenantId"]

    for path in ADMIN_ENDPOINTS:
        save(out, "admin" + path, *call("GET", path, root))
    for path, headers in ANON_ENDPOINTS:
        save(out, "anon" + path, *call("GET", path, headers=headers))
    qa_token = login(QA_ADMIN, QA_PASSWORD, tenant_code=QA_TENANT_CODE)
    qa_headers = {"X-Tenant-Code": QA_TENANT_CODE}
    for path in TENANT_ENDPOINTS:
        save(out, "tenant" + path, *call("GET", path, qa_token, headers=qa_headers))

    # 租户隔离检查
    results = []

    def check(name, ok, detail=""):
        results.append((name, ok, detail))

    _, t = call("GET", "/system/user/list?pageNum=1&pageSize=200", root)
    check("I1 默认租户的用户列表看不到测试租户的用户", QA_ADMIN not in user_names(t), str(user_names(t)))

    _, t = call("GET", "/system/user/list?pageNum=1&pageSize=200", qa_token, headers=qa_headers)
    names = user_names(t)
    check("I2 测试租户管理员只看到本租户用户", QA_ADMIN in names and "admin" not in names, str(names))

    _, t = call("GET", "/system/user/list?pageNum=1&pageSize=200", root, headers={"X-Tenant-Dynamic": qa_tid})
    names = user_names(t)
    check("I3 超管带动态租户头只看到目标租户", QA_ADMIN in names and "admin" not in names, str(names))

    _, t = call("GET", "/system/user/list?pageNum=1&pageSize=200", qa_token,
                headers={**qa_headers, "X-Tenant-Dynamic": "000000"})
    names = user_names(t)
    check("I4 非超管的动态租户头无效", "admin" not in names, str(names))

    status, t = call("GET", "/system/user/list?pageNum=1&pageSize=20", qa_token, headers={"X-Tenant-Code": "root"})
    check("I5 令牌租户与请求头租户不一致时拒绝", status == 401 or body_code(t) == 401, f"HTTP {status} code={body_code(t)}")

    status, t = call("GET", "/system/user/list?pageNum=1&pageSize=20")
    check("I6 未登录访问受保护接口被拒绝", status == 401 or body_code(t) == 401, f"HTTP {status} code={body_code(t)}")

    failed = 0
    for name, ok, detail in results:
        print(("通过 " if ok else "失败 ") + name + ("" if ok else f"  ->  {detail}"))
        failed += 0 if ok else 1
    with open(os.path.join(out, "_isolation.txt"), "w", encoding="utf-8") as f:
        for name, ok, detail in results:
            f.write(f"{'PASS' if ok else 'FAIL'}\t{name}\t{detail}\n")
    print(f"快照已写入 {out}，共 {len(os.listdir(out)) - 1} 个接口")
    sys.exit(1 if failed else 0)


def diff(a, b, path, out):
    if isinstance(a, dict) and isinstance(b, dict):
        ka = [k for k in a if k not in VOLATILE_KEYS]
        kb = [k for k in b if k not in VOLATILE_KEYS]
        for k in ka:
            if k not in b:
                out.append(f"{path}.{k}: 新快照缺少该字段")
        for k in kb:
            if k not in a:
                out.append(f"{path}.{k}: 新快照多出该字段，值 {json.dumps(b[k], ensure_ascii=False)[:80]}")
        common = [k for k in ka if k in b]
        if common != [k for k in kb if k in a]:
            out.append(f"{path}: 字段顺序变化 {common} -> {[k for k in kb if k in a]}")
        for k in common:
            diff(a[k], b[k], f"{path}.{k}", out)
    elif isinstance(a, list) and isinstance(b, list):
        if len(a) != len(b):
            out.append(f"{path}: 列表长度 {len(a)} -> {len(b)}")
        for i, (x, y) in enumerate(zip(a, b)):
            diff(x, y, f"{path}[{i}]", out)
    elif a != b or type(a) is not type(b):
        out.append(f"{path}: {json.dumps(a, ensure_ascii=False)[:80]} -> {json.dumps(b, ensure_ascii=False)[:80]}")


def compare(old, new):
    total = 0
    for name in sorted(os.listdir(old)):
        if not name.endswith(".json"):
            continue
        p_new = os.path.join(new, name)
        if not os.path.exists(p_new):
            print(f"== {name}: 新快照缺少该接口")
            total += 1
            continue
        a = json.load(open(os.path.join(old, name), encoding="utf-8"))
        b = json.load(open(p_new, encoding="utf-8"))
        out = []
        if a["status"] != b["status"]:
            out.append(f"HTTP 状态 {a['status']} -> {b['status']}")
        try:
            diff(json.loads(a["body"]), json.loads(b["body"]), "$", out)
        except ValueError:
            if a["body"] != b["body"]:
                out.append("响应不是 JSON，且内容不同")
        if out:
            total += len(out)
            print(f"== {name}")
            for line in out[:40]:
                print("   " + line)
            if len(out) > 40:
                print(f"   …… 另有 {len(out) - 40} 处")
    print(f"共 {total} 处差异")
    sys.exit(1 if total else 0)


if __name__ == "__main__":
    if len(sys.argv) >= 2 and sys.argv[1] == "setup":
        setup()
    elif len(sys.argv) == 3 and sys.argv[1] == "snapshot":
        snapshot(sys.argv[2])
    elif len(sys.argv) == 4 and sys.argv[1] == "compare":
        compare(sys.argv[2], sys.argv[3])
    else:
        print(__doc__)
        sys.exit(2)
