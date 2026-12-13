#!/usr/bin/env python3
"""
神访开发批次的接口验收脚本，按批次累积。只用标准库，只连本机启动的应用。

用法：
  python3 script/local/batch_checks.py b1        # 跑某一批的检查（含幂等的测试数据准备）
  python3 script/local/batch_checks.py all       # 跑全部已有批次

前提与 upgrade_baseline.py 相同：dev profile、验证码关闭、已运行过 upgrade_baseline.py setup（测试租户 qaiso）。
测试账号都以 qa 开头，只写开发库 mystery-local。
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import upgrade_baseline as ub  # noqa: E402

QA_PASSWORD = ub.QA_PASSWORD
RESULTS = []


def check(name, ok, detail=""):
    RESULTS.append((name, bool(ok), detail))
    print(("通过 " if ok else "失败 ") + name + ("" if ok else f"  ->  {detail}"))


def data(text):
    return json.loads(text).get("data")


def rows(text):
    return json.loads(text).get("rows", [])


def user_names(token, headers=None):
    _, t = ub.call("GET", "/system/user/list?pageNum=1&pageSize=200", token, headers=headers)
    return {r.get("userName") for r in rows(t)}


# ---------------------------------------------------------------- 测试数据


def ensure_role(admin, role_key, role_name, menu_ids):
    _, t = ub.call("GET", f"/system/role/list?pageNum=1&pageSize=100&roleKey={role_key}", admin)
    found = [r for r in rows(t) if r.get("roleKey") == role_key]
    if found:
        return found[0]["roleId"]
    status, t = ub.call("POST", "/system/role", admin, {
        "roleName": role_name, "roleKey": role_key, "roleSort": 90, "status": "0",
        "dataScope": "1", "menuCheckStrictly": True, "menuIds": menu_ids, "remark": "批次验收测试角色"})
    if ub.body_code(t) != 200:
        sys.exit(f"建角色 {role_key} 失败: HTTP {status} {t[:300]}")
    return ensure_role(admin, role_key, role_name, menu_ids)


def ensure_user(admin, user_name, role_id):
    _, t = ub.call("GET", f"/system/user/list?pageNum=1&pageSize=100&userName={user_name}", admin)
    if any(r.get("userName") == user_name for r in rows(t)):
        return
    status, t = ub.call("POST", "/system/user", admin, {
        "userName": user_name, "nickName": user_name, "password": QA_PASSWORD,
        "status": "0", "roleIds": [role_id], "remark": "批次验收测试账号"})
    if ub.body_code(t) != 200:
        sys.exit(f"建用户 {user_name} 失败: HTTP {status} {t[:300]}")


# ---------------------------------------------------------------- B1


def b1():
    """员工跨租户：默认租户下持有 system:tenant:switch 的员工可以切换，其他人不行。"""
    admin = ub.admin_token()
    qa = ub.find_qa_tenant(admin)
    if not qa:
        sys.exit("测试租户不存在，先运行 upgrade_baseline.py setup")
    qa_tid = qa["tenantId"]
    # 系统管理目录、用户管理页面；有切换权限的再加 2104
    switch_role = ensure_role(admin, "qa_staff_switch", "QA员工-可切换", [1, 100, 2104])
    plain_role = ensure_role(admin, "qa_staff_plain", "QA员工-不可切换", [1, 100])
    ensure_user(admin, "qastaff", switch_role)
    ensure_user(admin, "qastaff2", plain_role)

    staff = ub.login("qastaff", QA_PASSWORD, tenant_id="000000")
    plain = ub.login("qastaff2", QA_PASSWORD, tenant_id="000000")
    customer = ub.login(ub.QA_ADMIN, QA_PASSWORD, tenant_code=ub.QA_TENANT_CODE)
    switch = {"X-Tenant-Dynamic": qa_tid}

    names = user_names(staff)
    check("B1-1 员工不带切换头时看到默认租户的用户", "admin" in names and ub.QA_ADMIN not in names, str(names))
    names = user_names(staff, switch)
    check("B1-2 有切换权限的员工带切换头后只看到目标租户", ub.QA_ADMIN in names and "admin" not in names, str(names))
    names = user_names(plain, switch)
    check("B1-3 没有切换权限的员工带切换头无效", "admin" in names and ub.QA_ADMIN not in names, str(names))
    names = user_names(customer, {"X-Tenant-Code": ub.QA_TENANT_CODE, "X-Tenant-Dynamic": "000000"})
    check("B1-4 客户账号带切换头无效", ub.QA_ADMIN in names and "admin" not in names, str(names))
    names = user_names(admin, switch)
    check("B1-5 超管切换行为不变", ub.QA_ADMIN in names and "admin" not in names, str(names))

    _, t = ub.call("GET", "/system/user/getInfo", staff)
    perms = set(data(t).get("permissions", []))
    check("B1-6 员工的权限里有切换权限码", "system:tenant:switch" in perms, str(perms))
    _, t = ub.call("GET", "/system/menu/getRouters", staff)
    routes = data(t) or []
    names = [str(r.get("name")) for r in routes]
    check("B1-7 切换权限不生成路由、不带出租户管理目录",
          any("System" in n for n in names) and all("Tenant" not in n for n in names), str(names))

    def tenant_codes(token):
        _, t = ub.call("GET", "/auth/tenant/list", token, headers={"X-Tenant-Code": "root"})
        return {v.get("tenantId") for v in (data(t) or {}).get("voList") or []}
    codes = tenant_codes(staff)
    check("B1-8 有切换权限的员工能拿到全部租户供切换器选择", {"000000", qa_tid} <= codes, str(codes))
    # 注：没有切换权限的人在根域名下也会拿到全部租户——域名匹配不上时登录页要列出全部租户供选择，
    # 这是登录页的原有设计，不作为检查项。生产环境根域名配在默认租户的 domain 上时，非超管只拿到匹配的租户，
    # 所以 B1-8 的放开是必要的

    status, t = ub.call("GET", "/system/user/list?pageNum=1&pageSize=200", staff,
                        headers={"X-Tenant-Dynamic": "x' OR '1'='1"})
    names = {r.get("userName") for r in rows(t)} if status == 200 else set()
    check("B1-9 格式不合法的切换头被忽略，不进 SQL", status == 200 and "admin" in names and ub.QA_ADMIN not in names,
          f"HTTP {status} {names}")


BATCHES = {"b1": b1}

if __name__ == "__main__":
    if len(sys.argv) != 2 or sys.argv[1] not in list(BATCHES) + ["all"]:
        print(__doc__)
        sys.exit(2)
    for key in (BATCHES if sys.argv[1] == "all" else [sys.argv[1]]):
        print(f"== {key}")
        BATCHES[key]()
    failed = [r for r in RESULTS if not r[1]]
    print(f"共 {len(RESULTS)} 项，失败 {len(failed)} 项")
    sys.exit(1 if failed else 0)
