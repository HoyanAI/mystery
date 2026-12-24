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
import random
import re
import time
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import upgrade_baseline as ub  # noqa: E402

QA_PASSWORD = ub.QA_PASSWORD
RESULTS = []


def check(name, ok, detail=""):
    RESULTS.append((name, bool(ok), detail))
    print(("通过 " if ok else "失败 ") + name + ("" if ok else f"  ->  {detail}"))


def parse(text):
    try:
        return json.loads(text)
    except ValueError:
        return {}


def data(text):
    return parse(text).get("data")


def rows(text):
    return parse(text).get("rows", [])


def denied(status, text):
    """被拒绝：HTTP 403，或者 HTTP 200 而业务码为 401/403（Sa-Token 的权限校验返回这种形式）"""
    if status in (400, 403):
        return True
    # Sa-Token 防火墙拦下不规范的路径（含 ;、//、..）时返回纯文本“非法请求”
    return status == 200 and (ub.body_code(text) in (401, 403) or text.startswith("非法请求"))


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


def approver_token(admin):
    """另一位内部审批员工，用于验证非申请人也可以处理调价。"""
    role = ensure_role(admin, "qa_price_approver", "QA调价审批员", [24000, 24040, 24044, 2104])
    ensure_user(admin, "qaapprover", role)
    return ub.login("qaapprover", QA_PASSWORD, tenant_id="000000")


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


# ---------------------------------------------------------------- B2

VISITOR_CLIENT = "9f3c2a7e5b1d4c8e8a6f0b2d4e6c8a10"
QA_VISITOR_MOBILE = "13900000001"
MOCK_SMS = "123456"


def vcall(method, path, token=None, body=None, client=VISITOR_CLIENT):
    return ub.call(method, path, token, body, headers={"clientid": client})


def visitor_login(grant, mobile, secret, client=VISITOR_CLIENT):
    body = {"clientId": client, "grantType": grant, "mobile": mobile}
    body["password" if grant == "visitor_password" else "smsCode"] = secret
    status, t = vcall("POST", "/auth/login", body=body, client=client)
    d = json.loads(t)
    return (d.get("data") or {}).get("access_token"), d


def ensure_visitor(mobile):
    # 已能登录就不再注册：发送验证码同一手机号 60 秒只能一次，留给后面的短信登录检查
    token, _ = visitor_login("visitor_password", mobile, QA_PASSWORD)
    if token:
        vcall("POST", "/auth/logout", token)
        return
    status, t = vcall("POST", "/gs/m/auth/sms-code", body={"mobile": mobile, "scene": "register"})
    if ub.body_code(t) != 200:
        # 60 秒内重复发送会被限流；账号已存在时可以忽略
        return
    vcall("POST", "/gs/m/auth/register", body={"mobile": mobile, "smsCode": MOCK_SMS, "password": QA_PASSWORD,
                                               "email": "qa-visitor@example.com", "nickName": "QA访问员"})


def b2():
    """访问员登录与接口隔离：访问员只能用访问员端接口，后台用户不能用访问员端接口。"""
    ensure_visitor(QA_VISITOR_MOBILE)

    token, d = visitor_login("visitor_password", QA_VISITOR_MOBILE, QA_PASSWORD)
    check("B2-1 访问员密码登录成功", bool(token), str(d)[:200])
    status, t = vcall("GET", "/gs/m/profile", token)
    profile = data(t) or {}
    check("B2-2 访问员取得本人信息，不含密码", profile.get("mobile") == QA_VISITOR_MOBILE and "password" not in profile
          and profile.get("authStatus") == "registered", f"HTTP {status} {t[:200]}")

    status, t = vcall("GET", "/system/user/list?pageNum=1&pageSize=10", token)
    check("B2-3 访问员调后台接口被拒绝", denied(status, t) and not rows(t), f"HTTP {status} {t[:120]}")
    status, t = vcall("GET", "/system/user/getInfo", token)
    check("B2-3b 访问员调只需登录的后台接口也被拒绝（G1）", status == 403, f"HTTP {status} {t[:120]}")
    admin = ub.admin_token()
    status, t = ub.call("GET", "/gs/m/profile", admin)
    check("B2-4 后台用户调访问员端接口被拒绝（403）", status == 403, f"HTTP {status} {t[:120]}")
    status, t = ub.call("GET", "/gs/m/profile", token)
    check("B2-5 访问员令牌配后台客户端标识被拒绝", status == 401 or ub.body_code(t) == 401, f"HTTP {status} {t[:120]}")

    _, d = visitor_login("visitor_password", QA_VISITOR_MOBILE, QA_PASSWORD, client=ub.CLIENT_ID)
    check("B2-6 后台客户端不能用访问员登录方式", d.get("code") != 200, str(d)[:160])
    status, t = vcall("POST", "/auth/login", body={"clientId": VISITOR_CLIENT, "grantType": "password",
                                                   "tenantId": "000000", "username": "admin", "password": "admin123"})
    check("B2-7 访问员客户端不能用后台密码登录（授权类型精确匹配）", ub.body_code(t) != 200, t[:160])

    _, d = visitor_login("visitor_password", QA_VISITOR_MOBILE, "wrong-password")
    check("B2-8 密码错误登录失败", d.get("code") != 200, str(d)[:160])
    _, d = visitor_login("visitor_sms", QA_VISITOR_MOBILE, "000000")
    check("B2-9 短信验证码错误登录失败", d.get("code") != 200, str(d)[:160])

    status, t = vcall("POST", "/gs/m/auth/register", body={"mobile": QA_VISITOR_MOBILE, "smsCode": MOCK_SMS,
                                                          "password": QA_PASSWORD, "email": "x@example.com"})
    check("B2-10 已注册的手机号不能再注册", ub.body_code(t) != 200, t[:160])
    status, t = vcall("POST", "/gs/m/auth/register", body={"mobile": "123", "smsCode": "1", "password": "1",
                                                          "email": "bad"})
    check("B2-11 注册参数校验", ub.body_code(t) != 200, t[:160])

    status, t = vcall("POST", "/auth/logout", token)
    status2, t2 = vcall("GET", "/gs/m/profile", token)
    check("B2-12 退出后令牌失效", ub.body_code(t) == 200 and (status2 == 401 or ub.body_code(t2) == 401),
          f"logout {t[:80]} / profile HTTP {status2} {t2[:80]}")

    token3, _ = visitor_login("visitor_password", QA_VISITOR_MOBILE, QA_PASSWORD)
    status, t = vcall("DELETE", "/auth/unlock/1", token3)
    check("B2-15 访问员不能调后台的认证接口（解锁、绑定等）", status == 403, f"HTTP {status} {t[:120]}")
    status, t = vcall("GET", "/gs/m/../system/user/list?pageNum=1&pageSize=10", token3)
    check("B2-16 访问员用 .. 路径绕不到后台接口", denied(status, t) and not rows(t),
          f"HTTP {status} {t[:120]}")
    vcall("POST", "/auth/logout", token3)
    for variant in ["/gs;x/m/profile", "/gs//m/profile"]:
        status, t = ub.call("GET", variant, admin)
        check(f"B2-17 后台用户用变形路径 {variant} 访问访问员端被拒绝", denied(status, t) or status == 404,
              f"HTTP {status} {t[:120]}")

    import re
    def norm(msg):
        return re.sub(r"\d+", "N", msg or "")
    _, wrong = visitor_login("visitor_password", QA_VISITOR_MOBILE, "wrong-password")
    # 每轮用随机的未注册号码：固定号码会在多轮测试中累计失败而被锁定，提示变成“锁定”
    _, unknown = visitor_login("visitor_password", "137" + str(random.randint(10000000, 99999999)), "wrong-password")
    check("B2-18 未注册与密码错误的提示相同，不暴露手机号是否注册",
          norm(wrong.get("msg")) == norm(unknown.get("msg")) and wrong.get("code") != 200, f"{wrong} / {unknown}")
    token4, _ = visitor_login("visitor_password", QA_VISITOR_MOBILE, QA_PASSWORD)  # 清掉 QA 账号的失败计数
    vcall("POST", "/auth/logout", token4)
    last = {}
    locked_mobile = "136" + str(random.randint(10000000, 99999999))
    for _ in range(6):
        _, last = visitor_login("visitor_password", locked_mobile, "wrong-password")
    check("B2-19 连续失败后锁定（未注册的手机号同样计数）", "锁定" in (last.get("msg") or ""), str(last)[:160])

    # 短信登录放在最后：发送验证码同一手机号 60 秒只能一次
    status, t = vcall("POST", "/gs/m/auth/sms-code", body={"mobile": QA_VISITOR_MOBILE, "scene": "login"})
    if ub.body_code(t) == 200:
        token2, d = visitor_login("visitor_sms", QA_VISITOR_MOBILE, MOCK_SMS)
        check("B2-13 访问员短信登录成功", bool(token2), str(d)[:160])
        _, d = visitor_login("visitor_sms", QA_VISITOR_MOBILE, MOCK_SMS)
        check("B2-14 短信验证码只能用一次", d.get("code") != 200, str(d)[:160])
    else:
        check("B2-13 访问员短信登录（发送验证码被限流，60 秒后重跑）", False, t[:160])


# ---------------------------------------------------------------- B3



def random_mobile():
    return "139" + "".join(random.choice("0123456789") for _ in range(8))


def random_id_card():
    """生成校验位正确的 18 位身份证号（测试用，地区码 110101）"""
    body = "110101" + f"19{random.randint(70, 99)}{random.randint(1, 12):02d}{random.randint(1, 28):02d}" + f"{random.randint(0, 999):03d}"
    weights = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2]
    check = "10X98765432"[sum(int(c) * w for c, w in zip(body, weights)) % 11]
    return body + check


def new_visitor():
    """注册一个新访问员并登录，返回 (手机号, 令牌)"""
    mobile = random_mobile()
    _, t = vcall("POST", "/gs/m/auth/sms-code", body={"mobile": mobile, "scene": "register"})
    if ub.body_code(t) != 200:
        sys.exit(f"发送注册验证码失败：{t[:200]}")
    for _ in range(8):
        _, t = vcall("POST", "/gs/m/auth/register", body={"mobile": mobile, "smsCode": MOCK_SMS, "password": QA_PASSWORD,
                                                         "email": f"qa{mobile}@example.com"})
        # 注册按 IP 每 60 秒限 10 次（线上规则，不为测试放宽）；全量回归注册较多，遇到限流就等一会再试
        if "频繁" not in t:
            break
        time.sleep(10)
    if ub.body_code(t) != 200:
        sys.exit(f"注册失败：{t[:200]}")
    token, d = visitor_login("visitor_password", mobile, QA_PASSWORD)
    return mobile, token


def submit_auth(token, id_card, accepted=True, name="测试访问员"):
    _, t = vcall("POST", "/gs/m/auth-profile", token, {"realName": name, "idCard": id_card, "city": "上海",
                                                      "commitmentAccepted": accepted})
    return t


def find_visitor(admin, mobile, headers=None):
    _, t = ub.call("GET", f"/gs/visitor/list?pageNum=1&pageSize=10&mobile={mobile}", admin, headers=headers)
    found = [r for r in rows(t) if r.get("mobile") == mobile]
    return found[0] if found else None


def b3():
    """访问员子域：认证状态机、身份证号唯一、黑名单、停用、打码与权限。"""
    admin = ub.admin_token()
    mobile_a, token_a = new_visitor()
    mobile_b, token_b = new_visitor()
    mobile_c, token_c = new_visitor()
    id_a, id_b, id_c = random_id_card(), random_id_card(), random_id_card()

    _, t = vcall("GET", "/gs/m/profile", token_a)
    check("B3-1 新注册访问员为“已注册”，没有身份证号", (data(t) or {}).get("authStatus") == "registered"
          and not (data(t) or {}).get("idCard"), t[:200])
    t = submit_auth(token_a, id_a, accepted=False)
    check("B3-2 未同意承诺书不能提交认证", ub.body_code(t) != 200, t[:160])
    t = submit_auth(token_a, "110101199001011230")
    check("B3-3 身份证号校验位错误不能提交", ub.body_code(t) != 200, t[:160])
    t = submit_auth(token_a, id_a)
    _, p = vcall("GET", "/gs/m/profile", token_a)
    pa = data(p) or {}
    check("B3-4 提交认证后为“待审核”，本人看到的身份证号已打码", ub.body_code(t) == 200 and pa.get("authStatus") == "pending"
          and "*" in (pa.get("idCard") or "") and pa.get("commitmentSigned") is True, f"{t[:120]} / {p[:200]}")
    t = submit_auth(token_a, id_a)
    check("B3-5 待审核时不能重复提交", ub.body_code(t) != 200, t[:160])
    t = submit_auth(token_b, id_a)
    check("B3-6 同一身份证号不能被第二个访问员使用", ub.body_code(t) != 200, t[:160])

    va = find_visitor(admin, mobile_a)
    check("B3-7 有审核权限的员工看到完整身份证号", va is not None and va.get("idCard") == id_a, str(va)[:200])
    viewer_role = ensure_role(admin, "qa_visitor_viewer", "QA访问员只读", [20000, 20020, 20021])
    ensure_user(admin, "qaviewer", viewer_role)
    viewer = ub.login("qaviewer", QA_PASSWORD, tenant_id="000000")
    vv = find_visitor(viewer, mobile_a)
    check("B3-8 没有审核权限的员工看到打码的身份证号", vv is not None and "*" in (vv.get("idCard") or ""), str(vv)[:200])
    status, t = ub.call("POST", f"/gs/visitor/{va['visitorId']}/approve", viewer)
    check("B3-9 没有审核权限的员工不能审核", denied(status, t), f"HTTP {status} {t[:120]}")
    staff = ub.login("qastaff", QA_PASSWORD, tenant_id="000000")
    status, t = ub.call("GET", "/gs/visitor/list?pageNum=1&pageSize=10", staff)
    check("B3-10 没有访问员菜单权限的员工不能查看列表", denied(status, t) and not rows(t), f"HTTP {status} {t[:120]}")
    status, t = vcall("GET", "/gs/visitor/list?pageNum=1&pageSize=10", token_a)
    check("B3-11 访问员不能调后台的访问员接口", denied(status, t) and not rows(t), f"HTTP {status} {t[:120]}")

    _, t = ub.call("POST", f"/gs/visitor/{va['visitorId']}/approve", admin)
    _, p = vcall("GET", "/gs/m/profile", token_a)
    check("B3-12 审核通过后为“已认证”", ub.body_code(t) == 200 and (data(p) or {}).get("authStatus") == "verified", f"{t[:120]} / {p[:160]}")
    t = submit_auth(token_a, random_id_card())
    check("B3-13 已认证后不能再修改认证资料", ub.body_code(t) != 200, t[:160])
    _, t = ub.call("POST", f"/gs/visitor/{va['visitorId']}/approve", admin)
    check("B3-14 已认证的不能再次审核通过（状态机）", ub.body_code(t) != 200, t[:160])

    submit_auth(token_b, id_b)
    vb = find_visitor(admin, mobile_b)
    _, t = ub.call("POST", f"/gs/visitor/{vb['visitorId']}/reject", admin, {"reason": ""})
    check("B3-15 驳回必须填写原因", ub.body_code(t) != 200, t[:160])
    _, t = ub.call("POST", f"/gs/visitor/{vb['visitorId']}/reject", admin, {"reason": "身份证照片不清晰"})
    _, p = vcall("GET", "/gs/m/profile", token_b)
    pb = data(p) or {}
    check("B3-16 驳回后访问员看到“已驳回”和原因", ub.body_code(t) == 200 and pb.get("authStatus") == "rejected"
          and pb.get("authRejectReason") == "身份证照片不清晰", f"{t[:120]} / {p[:200]}")
    t = submit_auth(token_b, id_b)
    _, p = vcall("GET", "/gs/m/profile", token_b)
    check("B3-17 被驳回后可以重新提交", ub.body_code(t) == 200 and (data(p) or {}).get("authStatus") == "pending", t[:160])

    submit_auth(token_c, id_c)
    vc = find_visitor(admin, mobile_c)
    _, t = ub.call("POST", "/gs/blacklist", admin, {"visitorId": vc["visitorId"], "reason": "伪造现场照片"})
    check("B3-18 按访问员拉黑成功", ub.body_code(t) == 200, t[:160])
    vc2 = find_visitor(admin, mobile_c)
    check("B3-19 拉黑后访问员状态为“已拉黑”", (vc2 or {}).get("status") == "2", str(vc2)[:160])
    tok, d = visitor_login("visitor_password", mobile_c, QA_PASSWORD)
    check("B3-20 被拉黑的访问员不能登录", not tok, str(d)[:160])
    mobile_d, token_d = new_visitor()
    t = submit_auth(token_d, id_c)
    check("B3-21 黑名单里的身份证号不能再用于认证", ub.body_code(t) != 200, t[:160])
    _, t = ub.call("POST", "/gs/blacklist", admin, {"visitorId": vc["visitorId"], "reason": "重复"})
    check("B3-22 同一身份证号不能重复拉黑", ub.body_code(t) != 200, t[:160])
    _, t = ub.call("PUT", f"/gs/visitor/{vc['visitorId']}/status", admin, {"status": "0"})
    check("B3-23 已拉黑的不能通过停用启用接口恢复", ub.body_code(t) != 200, t[:160])
    _, t = ub.call("GET", "/gs/blacklist/list?pageNum=1&pageSize=50&status=0", admin)
    entry = [r for r in rows(t) if r.get("visitorId") in (vc["visitorId"], str(vc["visitorId"]))]
    _, t = ub.call("POST", f"/gs/blacklist/{entry[0]['blacklistId']}/release", admin, {"reason": "核实为误判"}) if entry else (0, "{}")
    tok, d = visitor_login("visitor_password", mobile_c, QA_PASSWORD)
    check("B3-24 解除黑名单后可以登录", bool(entry) and ub.body_code(t) == 200 and bool(tok), f"{entry} {t[:120]} {d}")

    raw_id = random_id_card()
    _, t = ub.call("POST", "/gs/blacklist", admin, {"idCard": raw_id, "realName": "张三", "reason": "其他项目违规"})
    check("B3-25 可以直接按身份证号拉黑（无对应访问员）", ub.body_code(t) == 200, t[:160])

    _, t = ub.call("PUT", f"/gs/visitor/{va['visitorId']}/status", admin, {"status": "1"})
    tok, _ = visitor_login("visitor_password", mobile_a, QA_PASSWORD)
    check("B3-26 停用后不能登录", ub.body_code(t) == 200 and not tok, t[:160])
    _, t = ub.call("PUT", f"/gs/visitor/{va['visitorId']}/status", admin, {"status": "0"})
    tok, _ = visitor_login("visitor_password", mobile_a, QA_PASSWORD)
    check("B3-27 启用后可以登录", ub.body_code(t) == 200 and bool(tok), t[:160])

    qa = ub.find_qa_tenant(admin)
    switched = find_visitor(admin, mobile_a, headers={"X-Tenant-Dynamic": qa["tenantId"]})
    check("B3-28 访问员是平台级数据，切换租户后仍能查到", switched is not None, str(switched)[:120])

    # 审查补充：停用后被拉黑再解除，应恢复为停用，而不是正常
    mobile_e, token_e = new_visitor()
    submit_auth(token_e, random_id_card())
    ve = find_visitor(admin, mobile_e)
    ub.call("PUT", f"/gs/visitor/{ve['visitorId']}/status", admin, {"status": "1"})
    ub.call("POST", "/gs/blacklist", admin, {"visitorId": ve["visitorId"], "reason": "停用后又发现违规"})
    _, t = ub.call("GET", "/gs/blacklist/list?pageNum=1&pageSize=50&status=0", admin)
    entry = [r for r in rows(t) if str(r.get("visitorId")) == str(ve["visitorId"])]
    if entry:
        ub.call("POST", f"/gs/blacklist/{entry[0]['blacklistId']}/release", admin, {"reason": "解除"})
    ve2 = find_visitor(admin, mobile_e)
    check("B3-29 停用后被拉黑再解除，恢复为停用", bool(entry) and (ve2 or {}).get("status") == "1", str(ve2)[:160])

    # 审查补充：停用后旧令牌立即失效
    mobile_f, token_f = new_visitor()
    vf = find_visitor(admin, mobile_f)
    ub.call("PUT", f"/gs/visitor/{vf['visitorId']}/status", admin, {"status": "1"})
    status, t = vcall("GET", "/gs/m/profile", token_f)
    check("B3-30 停用后访问员的旧令牌立即失效", status == 401 or ub.body_code(t) == 401, f"HTTP {status} {t[:120]}")


# ---------------------------------------------------------------- B4

import io  # noqa: E402
import urllib.request  # noqa: E402
import uuid  # noqa: E402
import zipfile  # noqa: E402
from xml.sax.saxutils import escape  # noqa: E402


def make_xlsx(rows_):
    """只用标准库生成一个单工作表的 xlsx，单元格用内联字符串"""
    def col(i):
        return chr(ord("A") + i)
    sheet_rows = []
    for r, row in enumerate(rows_, start=1):
        cells = "".join(f'<c r="{col(i)}{r}" t="inlineStr"><is><t>{escape(str(v))}</t></is></c>' for i, v in enumerate(row))
        sheet_rows.append(f'<row r="{r}">{cells}</row>')
    files = {
        "[Content_Types].xml": '<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>',
        "_rels/.rels": '<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>',
        "xl/workbook.xml": '<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets></workbook>',
        "xl/_rels/workbook.xml.rels": '<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>',
        "xl/worksheets/sheet1.xml": '<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>' + "".join(sheet_rows) + '</sheetData></worksheet>',
    }
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        for name, content in files.items():
            z.writestr(name, content)
    return buf.getvalue()


def upload(path, token, filename, content, fields, headers):
    boundary = uuid.uuid4().hex
    parts = []
    for k, v in fields.items():
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode())
    parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
                 f'Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet\r\n\r\n'.encode() + content + b"\r\n")
    parts.append(f"--{boundary}--\r\n".encode())
    h = {"Content-Type": f"multipart/form-data; boundary={boundary}", "clientid": ub.CLIENT_ID, "Authorization": "Bearer " + token}
    h.update(headers)
    req = urllib.request.Request(ub.BASE + path, data=b"".join(parts), method="POST", headers=h)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode(errors="replace")


def ensure_tenant(admin, code, company):
    _, t = ub.call("GET", f"/system/tenant/list?pageNum=1&pageSize=50&tenantCode={code}", admin)
    found = [r for r in rows(t) if r.get("tenantCode") == code]
    if found:
        return found[0]["tenantId"]
    _, t = ub.call("GET", "/system/tenant/package/list?pageNum=1&pageSize=50", admin)
    package_id = rows(t)[0]["packageId"]
    _, t = ub.call("POST", "/system/tenant", admin, {"tenantCode": code, "companyName": company, "contactUserName": "qa",
                                                      "contactPhone": "13800000000", "username": "qaadmin", "password": QA_PASSWORD,
                                                      "packageId": package_id})
    if ub.body_code(t) != 200:
        sys.exit(f"建租户 {code} 失败：{t[:200]}")
    return ensure_tenant(admin, code, company)


def b4():
    """门店与客户账号：租户级、员工须切换租户、客户只看授权门店。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    other_tid = ensure_tenant(admin, "qaiso2", "QA隔离测试租户二")
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    in_other = {"X-Tenant-Dynamic": other_tid}
    tag = str(random.randint(100000, 999999))

    _, t = ub.call("GET", "/gs/store/list?pageNum=1&pageSize=10", admin)
    check("B4-1 员工未切换到品牌租户时不能管理门店", ub.body_code(t) != 200 and "切换" in (parse(t).get("msg") or ""), t[:160])

    def add_store(headers, code, name="QA门店"):
        _, t = ub.call("POST", "/gs/store", admin, {"storeCode": code, "storeName": name, "province": "上海",
                                                   "city": "上海", "region": "华东", "subRegion": "上海一区",
                                                   "address": "测试路 1 号"}, headers=headers)
        return t
    t1 = add_store(in_qa, f"QA{tag}A")
    t2 = add_store(in_qa, f"QA{tag}B")
    check("B4-2 切换租户后可以新增门店", ub.body_code(t1) == 200 and ub.body_code(t2) == 200, f"{t1[:100]} / {t2[:100]}")
    t = add_store(in_qa, f"QA{tag}A")
    check("B4-3 同一租户内门店编码不能重复", ub.body_code(t) != 200, t[:160])
    t = add_store(in_other, f"QA{tag}A")
    check("B4-4 不同租户可以使用相同的门店编码", ub.body_code(t) == 200, t[:160])

    def stores(token, headers=None, code=None):
        q = f"&storeCode={code}" if code else ""
        _, t = ub.call("GET", f"/gs/store/list?pageNum=1&pageSize=200{q}", token, headers=headers)
        return rows(t)
    qa_codes = {r["storeCode"] for r in stores(admin, in_qa) if r["storeCode"].startswith(f"QA{tag}")}
    other_codes = {r["storeCode"] for r in stores(admin, in_other) if r["storeCode"].startswith(f"QA{tag}")}
    check("B4-5 门店按租户隔离", qa_codes == {f"QA{tag}A", f"QA{tag}B"} and other_codes == {f"QA{tag}A"},
          f"{qa_codes} / {other_codes}")

    xlsx = make_xlsx([["门店编码", "门店名称", "省份", "城市", "大区", "小区", "地址"],
                      [f"QA{tag}C", "导入门店C", "江苏", "南京", "华东", "南京一区", "测试路 3 号"],
                      [f"QA{tag}C", "重复编码", "江苏", "南京", "华东", "南京一区", "测试路 4 号"],
                      ["", "缺编码", "江苏", "南京", "华东", "", ""],
                      [f"QA{tag}A", "已有编码", "上海", "上海", "华东", "", ""]])
    status, t = upload("/gs/store/importData", admin, "stores.xlsx", xlsx, {"updateSupport": "false"}, in_qa)
    msg = parse(t).get("msg") or ""
    imported = {r["storeCode"] for r in stores(admin, in_qa) if r["storeCode"].startswith(f"QA{tag}")}
    check("B4-6 导入：合法行入库，其余行不入库", imported == {f"QA{tag}A", f"QA{tag}B", f"QA{tag}C"},
          f"{imported} / {msg[:200]}")
    lines = [ln for ln in msg.split("\n") if ln.strip()]
    check("B4-6b 导入结果逐行列出失败原因，用换行分隔", "<br" not in msg and len(lines) >= 4
          and "重复" in msg and "已存在" in msg, msg[:300])

    s_a = [r for r in stores(admin, in_qa) if r["storeCode"] == f"QA{tag}A"][0]
    s_b = [r for r in stores(admin, in_qa) if r["storeCode"] == f"QA{tag}B"][0]

    cust_name = f"qacust{tag}"
    _, t = ub.call("POST", "/gs/customer", admin, {"userName": cust_name, "nickName": "QA客户", "password": QA_PASSWORD,
                                                  "phonenumber": "135" + tag + "00", "email": f"qa-cust{tag}@example.com",
                                                  "accountKind": "sub", "audioAllowed": "0", "attachmentAllowed": "1",
                                                  "appealAllowed": "1"}, headers=in_qa)
    check("B4-7 员工在品牌租户里新建客户账号", ub.body_code(t) == 200, t[:160])
    _, t = ub.call("GET", f"/gs/customer/list?pageNum=1&pageSize=50&userName={cust_name}", admin, headers=in_qa)
    cust = [r for r in rows(t) if r.get("userName") == cust_name]
    check("B4-8 客户账号出现在当前租户的客户列表里", bool(cust), t[:200])
    names = user_names(admin, in_qa)
    check("B4-9 客户账号是品牌租户的后台用户（sys_user）", cust_name in names, str(names)[:200])
    cust_id = cust[0]["userId"] if cust else None

    customer = ub.login(cust_name, QA_PASSWORD, tenant_code=ub.QA_TENANT_CODE)
    ch = {"X-Tenant-Code": ub.QA_TENANT_CODE}

    def portal_codes():
        _, t = ub.call("GET", "/gs/portal/stores", customer, headers=ch)
        d = data(t)
        lst = d if isinstance(d, list) else rows(t)
        return {r.get("storeCode") for r in lst}, t
    codes, t = portal_codes()
    check("B4-10 未授权门店时客户看到空列表", codes == set() and ub.body_code(t) == 200, t[:160])

    def authorize(mode, ids):
        _, t = ub.call("PUT", "/gs/customer/stores", admin, {"userIds": [cust_id], "storeIds": ids, "mode": mode}, headers=in_qa)
        return t
    authorize("add", [s_a["storeId"]])
    codes, _ = portal_codes()
    check("B4-11 追加授权后只看到授权的门店", codes == {f"QA{tag}A"}, str(codes))
    authorize("add", [s_b["storeId"]])
    codes, _ = portal_codes()
    check("B4-12 再追加后看到两家", codes == {f"QA{tag}A", f"QA{tag}B"}, str(codes))
    authorize("remove", [s_a["storeId"]])
    codes, _ = portal_codes()
    check("B4-13 移除授权", codes == {f"QA{tag}B"}, str(codes))
    authorize("replace", [s_a["storeId"]])
    codes, _ = portal_codes()
    check("B4-14 覆盖授权", codes == {f"QA{tag}A"}, str(codes))
    other_store = [r for r in stores(admin, in_other) if r["storeCode"] == f"QA{tag}A"][0]
    t = authorize("add", [other_store["storeId"]])
    codes, _ = portal_codes()
    check("B4-15 不能把其他租户的门店授权给本租户客户", ub.body_code(t) != 200 and codes == {f"QA{tag}A"}, f"{t[:120]} {codes}")

    status, t = ub.call("GET", "/gs/store/list?pageNum=1&pageSize=10", customer, headers=ch)
    check("B4-16 客户不能调门店管理接口", denied(status, t) and not rows(t), f"HTTP {status} {t[:120]}")
    status, t = ub.call("GET", "/gs/customer/list?pageNum=1&pageSize=10", customer, headers=ch)
    check("B4-17 客户不能调客户账号管理接口", denied(status, t) and not rows(t), f"HTTP {status} {t[:120]}")
    vtoken, _ = visitor_login("visitor_password", QA_VISITOR_MOBILE, QA_PASSWORD)
    status, t = vcall("GET", "/gs/portal/stores", vtoken)
    check("B4-18 访问员不能调客户门户接口", denied(status, t), f"HTTP {status} {t[:120]}")
    _, t = ub.call("GET", "/gs/portal/stores", admin, headers=in_qa)
    d = data(t)
    staff_codes = {r.get("storeCode") for r in (d if isinstance(d, list) else rows(t))}
    check("B4-19 员工在门户接口看到当前租户全部门店", {f"QA{tag}A", f"QA{tag}B"} <= staff_codes, str(staff_codes)[:160])

    # 客户账号接口不能操作非客户用户（员工或租户管理员）
    _, t = ub.call("GET", "/system/user/list?pageNum=1&pageSize=50&userName=qaadmin", admin, headers=in_qa)
    tenant_admin = [r for r in rows(t) if r.get("userName") == "qaadmin"]
    _, t = ub.call("PUT", f"/gs/customer/{tenant_admin[0]['userId']}/password", admin, {"password": "Changed@123"}, headers=in_qa) \
        if tenant_admin else (0, "{}")
    check("B4-23 客户账号接口不能重置非客户用户的密码", bool(tenant_admin) and ub.body_code(t) != 200, t[:160])

    # 删除门店时清掉对它的授权
    t3 = add_store(in_qa, f"QA{tag}D")
    s_d = [r for r in stores(admin, in_qa) if r["storeCode"] == f"QA{tag}D"][0]
    authorize("add", [s_d["storeId"]])
    codes_before, _ = portal_codes()
    ub.call("DELETE", f"/gs/store/{s_d['storeId']}", admin, headers=in_qa)
    codes_after, _ = portal_codes()
    check("B4-24 删除门店后客户不再看到它", f"QA{tag}D" in codes_before and f"QA{tag}D" not in codes_after,
          f"{codes_before} -> {codes_after}")
    _, t = ub.call("DELETE", f"/gs/store/{other_store['storeId']}", admin, headers=in_qa)
    check("B4-25 不能删除其他租户的门店（不再静默成功）", ub.body_code(t) != 200, t[:160])

    old_customer_token = customer
    _, t = ub.call("PUT", f"/gs/customer/{cust_id}/status", admin, {"status": "1"}, headers=in_qa)
    status, t2 = ub.call("GET", "/gs/portal/stores", old_customer_token, headers=ch)
    check("B4-26 停用客户账号后旧令牌立即失效", status == 401 or ub.body_code(t2) == 401, f"HTTP {status} {t2[:120]}")
    try:
        ub.login(cust_name, QA_PASSWORD, tenant_code=ub.QA_TENANT_CODE)
        disabled_login = True
    except SystemExit:
        disabled_login = False
    check("B4-20 停用的客户账号不能登录", ub.body_code(t) == 200 and not disabled_login, t[:120])

    _, t = ub.call("DELETE", f"/gs/store/{s_b['storeId']}", admin, headers=in_qa)
    check("B4-21 未被使用的门店可以删除", ub.body_code(t) == 200, t[:120])
    _, t = ub.call("PUT", f"/gs/store/{s_a['storeId']}/status", admin, {"status": "1"}, headers=in_qa)
    check("B4-22 门店可以停用", ub.body_code(t) == 200, t[:120])


# ---------------------------------------------------------------- B5

def sample_schema(score_q2=10):
    """两个模块：迎宾（单选带跳转、多选）、陈列（评分、CK 判定、对访问员隐藏）"""
    return [
        {"type": "gsModule", "field": "m_welcome", "title": "迎宾", "children": [
            {"type": "radio", "field": "q_greet", "title": "是否主动问候",
             "options": [{"label": "是", "value": "o1", "score": 10}, {"label": "否", "value": "o2", "score": 0}],
             "gs": {"kind": "single", "score": 10, "weight": 1, "required": True, "scoreSource": "visitor",
                    "jumps": {"o2": "q_rate"}}},
            {"type": "checkbox", "field": "q_words", "title": "使用了哪些礼貌用语",
             "options": [{"label": "您好", "value": "a", "score": 6}, {"label": "欢迎", "value": "b", "score": 6}],
             "gs": {"kind": "multi", "score": score_q2, "weight": 1, "required": False, "scoreSource": "visitor"}},
        ]},
        {"type": "gsModule", "field": "m_display", "title": "陈列", "children": [
            {"type": "rate", "field": "q_rate", "title": "整体整洁度",
             "gs": {"kind": "rating", "maxRating": 5, "score": 10, "weight": 2, "required": True, "scoreSource": "visitor"}},
            {"type": "input", "field": "q_ck", "title": "陈列是否符合标准（CK 判定）",
             "gs": {"kind": "text", "score": 10, "weight": 1, "required": False, "scoreSource": "ck",
                    "hiddenFromVisitor": True}},
        ]},
    ]


def b5():
    """问卷后端：草稿、脚本校验、试填计分、发布检查、版本、隔离。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    other_tid = ensure_tenant(admin, "qaiso2", "QA隔离测试租户二")
    in_qa, in_other = {"X-Tenant-Dynamic": qa_tid}, {"X-Tenant-Dynamic": other_tid}
    tag = str(random.randint(100000, 999999))

    _, t = ub.call("GET", "/gs/project/list?pageNum=1&pageSize=10", admin)
    check("B5-1 未切换到品牌租户时不能管理项目", ub.body_code(t) != 200, t[:120])
    _, t = ub.call("POST", "/gs/project", admin, {"projectName": f"QA项目{tag}", "contractInfo": "合同 A"}, headers=in_qa)
    _, t2 = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA项目{tag}", admin, headers=in_qa)
    proj = [r for r in rows(t2) if r.get("projectName") == f"QA项目{tag}"]
    check("B5-2 新建项目", ub.body_code(t) == 200 and bool(proj), f"{t[:100]} / {t2[:100]}")
    project_id = proj[0]["projectId"]

    _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": project_id, "questionnaireName": f"QA问卷{tag}",
                                                       "scoreMode": "pass_rate"}, headers=in_qa)
    qid = data(t)
    check("B5-3 新建问卷返回编号", ub.body_code(t) == 200 and qid, t[:120])

    bad = sample_schema()
    bad[0]["children"][0]["props"] = {"onClick": "alert(1)"}
    bad[0]["children"][0]["on"] = {"change": "[[FORM-CREATE-PREFIX-function(){}-FORM-CREATE-SUFFIX]]"}
    _, t = ub.call("PUT", f"/gs/questionnaire/{qid}/draft", admin, {"schema": bad}, headers=in_qa)
    check("B5-4 含脚本的结构被拒绝", ub.body_code(t) != 200, t[:160])
    ok_text = sample_schema()
    ok_text[0]["children"][0]["title"] = "function 键是否可用"
    _, t = ub.call("PUT", f"/gs/questionnaire/{qid}/draft", admin, {"schema": ok_text}, headers=in_qa)
    check("B5-5 正常文本里出现 function 字样不误杀", ub.body_code(t) == 200, t[:160])
    _, t = ub.call("PUT", f"/gs/questionnaire/{qid}/draft", admin, {"schema": sample_schema()}, headers=in_qa)
    check("B5-6 保存合法草稿", ub.body_code(t) == 200, t[:160])

    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    check("B5-7 未试填不能发布", ub.body_code(t) != 200, t[:160])

    def trial(answers):
        _, t = ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin, {"answers": answers}, headers=in_qa)
        return data(t) or {}, t
    r, t = trial({"q_greet": "o2", "q_words": ["a"], "q_rate": 4})
    check("B5-8 选“否”跳到 q_rate，跳过 q_words，被跳过的作答不计分",
          set(r.get("skipped", [])) == {"q_words"} and r.get("questionScores", {}).get("q_words") is None, t[:300])
    # q_greet 0/10、q_rate 8/10，跳过的 q_words 与隐藏的 q_ck 不计分。
    check("B5-9 通过率模式排除跳过题和隐藏题", abs((r.get("total") or -1) - 40) < 0.02
          and r.get("questionScores", {}).get("q_ck") is None, t[:300])
    r, t = trial({"q_greet": "o1", "q_words": ["a", "b"], "q_rate": 5, "q_ck": {"judged": 10}})
    check("B5-10 多选得分封顶、全部满分时总分 100", r.get("questionScores", {}).get("q_words") == 10
          and abs((r.get("total") or 0) - 100) < 0.02, t[:300])
    check("B5-11 模块分按模块计算", abs((r.get("moduleScores", {}).get("m_welcome") or 0) - 100) < 0.02, t[:300])
    r, t = trial({"q_words": ["a"]})
    check("B5-12 必答未答被列出，试填不通过", set(r.get("missingRequired", [])) >= {"q_greet", "q_rate"}
          and r.get("passed") is False, t[:300])
    r, t = trial({"q_greet": "o1", "q_rate": 3})
    check("B5-13 试填通过", r.get("passed") is True, t[:200])

    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    ver = data(t) or {}
    check("B5-14 试填后可以发布，生成第 1 版", ub.body_code(t) == 200 and ver.get("versionNo") == 1, t[:160])
    _, t = ub.call("GET", f"/gs/questionnaire/version/{ver.get('versionId')}", admin, headers=in_qa)
    v = data(t) or {}
    keys = [q.get("questionKey") for q in v.get("questions", [])]
    check("B5-15 版本有题目表，顺序与结构一致", keys == ["q_greet", "q_words", "q_rate", "q_ck"]
          and len(v.get("modules", [])) == 2, t[:300])

    changed = sample_schema()
    changed[1]["children"][1]["gs"]["kind"] = "number"
    _, t = ub.call("PUT", f"/gs/questionnaire/{qid}/draft", admin, {"schema": changed}, headers=in_qa)
    trial({"q_greet": "o1", "q_rate": 3})
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    check("B5-16 已发布的题目标识不能换题型", ub.body_code(t) != 200, t[:200])

    bad_jump = sample_schema()
    bad_jump[1]["children"][0]["gs"]["jumps"] = {"x": "q_greet"}
    _, t = ub.call("PUT", f"/gs/questionnaire/{qid}/draft", admin, {"schema": bad_jump}, headers=in_qa)
    trial({"q_greet": "o1", "q_rate": 3})
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    check("B5-17 跳转只能向后且只能在单选题上", ub.body_code(t) != 200, t[:200])

    hidden_bad = sample_schema()
    hidden_bad[1]["children"][1]["gs"]["scoreSource"] = "visitor"
    _, t = ub.call("PUT", f"/gs/questionnaire/{qid}/draft", admin, {"schema": hidden_bad}, headers=in_qa)
    trial({"q_greet": "o1", "q_rate": 3})
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    check("B5-18 对访问员隐藏的计分题来源必须是 CK", ub.body_code(t) != 200, t[:200])

    _, t = ub.call("PUT", f"/gs/questionnaire/{qid}/draft", admin, {"schema": sample_schema(score_q2=12)}, headers=in_qa)
    trial({"q_greet": "o1", "q_rate": 3})
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    check("B5-19 修正后发布第 2 版", ub.body_code(t) == 200 and (data(t) or {}).get("versionNo") == 2, t[:160])
    _, t = ub.call("GET", f"/gs/questionnaire/version/{ver.get('versionId')}", admin, headers=in_qa)
    v1 = data(t) or {}
    q2 = [q for q in v1.get("questions", []) if q.get("questionKey") == "q_words"]
    # 框架把 BigDecimal 序列化成字符串（如 "10.00"）
    check("B5-20 第 1 版不受后续修改影响", q2 and float(q2[0].get("score")) == 10, str(q2)[:160])

    _, t = ub.call("GET", f"/gs/questionnaire/{qid}", admin, headers=in_other)
    check("B5-21 其他租户看不到这份问卷", ub.body_code(t) != 200 or not data(t), t[:120])
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/clone", admin, {"projectId": project_id,
                                                                    "questionnaireName": f"QA问卷{tag}-克隆"}, headers=in_qa)
    clone_id = data(t)
    _, t2 = ub.call("GET", f"/gs/questionnaire/{clone_id}", admin, headers=in_qa)
    check("B5-22 克隆问卷得到相同的草稿结构", ub.body_code(t) == 200 and len((data(t2) or {}).get("schema") or []) == 2, t2[:160])
    _, t = ub.call("DELETE", f"/gs/questionnaire/{qid}", admin, headers=in_qa)
    check("B5-23 已发布过的问卷不能删除", ub.body_code(t) != 200, t[:120])

    vtoken, _ = visitor_login("visitor_password", QA_VISITOR_MOBILE, QA_PASSWORD)
    status, t = vcall("GET", f"/gs/questionnaire/{qid}", vtoken)
    check("B5-24 访问员不能调问卷管理接口", denied(status, t), f"HTTP {status} {t[:100]}")


# ---------------------------------------------------------------- B6

def b6():
    """按模板批量导题：多模块、同名模块合并、逐行报错整批不写入、导入后须重新试填。"""
    admin = ub.admin_token()
    in_qa = {"X-Tenant-Dynamic": ub.find_qa_tenant(admin)["tenantId"]}
    tag = str(random.randint(100000, 999999))
    ub.call("POST", "/gs/project", admin, {"projectName": f"QA导题{tag}"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA导题{tag}", admin, headers=in_qa)
    project_id = rows(t)[0]["projectId"]
    _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": project_id, "questionnaireName": f"QA导题问卷{tag}",
                                                       "scoreMode": "pass_rate", "schema": sample_schema()}, headers=in_qa)
    qid = data(t)
    ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin, {"answers": {"q_greet": "o1", "q_rate": 3}}, headers=in_qa)

    head = ["模块", "题目", "题型", "选项", "选项分值", "分值", "权重", "必答", "评分来源", "对访问员隐藏", "对客户隐藏"]
    bad = make_xlsx([head,
                     ["陈列", "货架是否整齐", "单选", "是|否", "5", "5", "1", "是", "访问员", "否", "否"],
                     ["陈列", "", "单行文本", "", "", "0", "1", "否", "", "否", "否"],
                     ["收银", "收银员是否唱收唱付", "神秘题型", "", "", "5", "1", "否", "CK", "否", "否"],
                     ["收银", "小票照片", "图片", "", "", "5", "1", "是", "访问员", "是", "否"]])
    status, t = upload(f"/gs/questionnaire/{qid}/importQuestions", admin, "q.xlsx", bad, {}, in_qa)
    msg = parse(t).get("msg") or ""
    _, d = ub.call("GET", f"/gs/questionnaire/{qid}", admin, headers=in_qa)
    count_after_bad = sum(len(m.get("children", [])) for m in (data(d) or {}).get("schema", []))
    check("B6-1 有错误行时整批不写入，逐行列出原因", ub.body_code(t) != 200 and count_after_bad == 4
          and len([x for x in msg.split("\n") if x.strip()]) >= 4, f"HTTP {status} {msg[:300]}")

    good = make_xlsx([head,
                      ["陈列", "货架是否整齐", "单选", "是|否", "5|0", "5", "1", "是", "访问员", "否", "否"],
                      ["陈列", "价签是否清晰", "多选", "价格|品名|规格", "2|2|2", "6", "1", "否", "访问员", "否", "否"],
                      ["收银", "收银员是否唱收唱付", "单行文本", "", "", "5", "1", "否", "CK", "是", "否"],
                      ["收银", "收银录音", "音频", "", "", "0", "1", "是", "", "否", "是"]])
    status, t = upload(f"/gs/questionnaire/{qid}/importQuestions", admin, "q.xlsx", good, {}, in_qa)
    _, d = ub.call("GET", f"/gs/questionnaire/{qid}", admin, headers=in_qa)
    detail = data(d) or {}
    modules = detail.get("schema", [])
    titles = [m.get("title") for m in modules]
    display = [m for m in modules if m.get("title") == "陈列"]
    check("B6-2 合法文件导入成功，同名的“陈列”模块合并，新增“收银”模块",
          ub.body_code(t) == 200 and titles == ["迎宾", "陈列", "收银"] and display and len(display[0]["children"]) == 4,
          f"{t[:160]} / {titles}")
    imported = [q for m in modules for q in m.get("children", []) if q.get("title") == "价签是否清晰"]
    q = imported[0] if imported else {}
    check("B6-3 导入的题目符合契约：field 前缀、选项值自动生成、分值与题型",
          q.get("field", "").startswith("q_") and q.get("gs", {}).get("kind") == "multi"
          and len(q.get("options", [])) == 3 and all(o.get("value") for o in q.get("options", [])), str(q)[:300])
    check("B6-4 导入后草稿须重新试填", detail.get("trialPassed") is False, str(detail.get("trialPassed")))
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    check("B6-5 导入后未试填不能发布", ub.body_code(t) != 200, t[:160])
    answers = {"q_greet": "o1", "q_rate": 3}
    for m in modules:
        for qq in m.get("children", []):
            if qq.get("gs", {}).get("required") and qq["field"] not in answers:
                kind = qq["gs"]["kind"]
                answers[qq["field"]] = qq["options"][0]["value"] if kind == "single" else {"judged": 0}
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin, {"answers": answers}, headers=in_qa)
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    check("B6-6 试填后可以发布导入的问卷", ub.body_code(t) == 200, t[:200])


# ---------------------------------------------------------------- B7

def published_questionnaire(admin, in_qa, tag):
    """建项目、问卷并发布第 1 版，返回 (projectId, versionId)"""
    ub.call("POST", "/gs/project", admin, {"projectName": f"QA轮次{tag}"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA轮次{tag}", admin, headers=in_qa)
    project_id = rows(t)[0]["projectId"]
    _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": project_id, "questionnaireName": f"QA轮次问卷{tag}",
                                                       "scoreMode": "pass_rate", "schema": sample_schema()}, headers=in_qa)
    qid = data(t)
    ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin, {"answers": {"q_greet": "o1", "q_rate": 3}}, headers=in_qa)
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    return project_id, (data(t) or {}).get("versionId")


def b7():
    """轮次与单店任务：名单、发布生成任务与快照、增补、调价审批、取消撤回、配置快照、门店使用。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    in_other = {"X-Tenant-Dynamic": ensure_tenant(admin, "qaiso2", "QA隔离测试租户二")}
    tag = str(random.randint(100000, 999999))
    project_id, version_id = published_questionnaire(admin, in_qa, tag)

    codes = [f"R{tag}{i}" for i in range(4)]
    for c in codes:
        ub.call("POST", "/gs/store", admin, {"storeCode": c, "storeName": f"轮次门店{c}", "city": "杭州", "region": "华东",
                                             "subRegion": "杭州一区", "address": "原地址"}, headers=in_qa)

    ub.call("PUT", "/gs/config", admin, {"auditSteps": [{"key": "ck", "name": "CK 评分", "passTo": "qc", "returnTo": ["visitor"]},
                                                         {"key": "qc", "name": "QC 终审", "passTo": "release", "returnTo": ["visitor", "ck"]}],
                                         "reminderHoursEnabled": True, "reminderHours": 72, "reminderDaysEnabled": True,
                                         "reminderDays": 7, "qcSampleRate": 20, "priceApprovalRatio": 30,
                                         "repeatLimitMonths": 6, "appealWindowDays": 7}, headers=in_qa)

    _, t = ub.call("POST", "/gs/round", admin, {"projectId": project_id, "roundName": f"QA第1轮{tag}", "versionId": version_id,
                                               "startDate": "2026-12-15", "endDate": "2027-01-15",
                                               "admissionRequired": True}, headers=in_qa)
    round_id = data(t)
    check("B7-1 新建轮次", ub.body_code(t) == 200 and round_id, t[:160])

    bad = make_xlsx([["门店编码", "基准价"], [codes[0], "100"], [codes[0], "100"], ["不存在的编码", "100"], [codes[1], "-5"]])
    status, t = upload(f"/gs/round/{round_id}/stores/import", admin, "list.xlsx", bad, {"mode": "replace"}, in_qa)
    _, t2 = ub.call("GET", f"/gs/round/{round_id}/stores", admin, headers=in_qa)
    lst = data(t2) if isinstance(data(t2), list) else rows(t2)
    err_rows = (parse(t).get("data") or {}).get("rows") or []
    err_text = " ".join(f"{r.get('storeCode', '')} {r.get('message', '')}" for r in err_rows) + (parse(t).get("msg") or "")
    check("B7-2 名单导入：重复、匹配不上、基准价非法逐行列出，整批不写入",
          ub.body_code(t) != 200 and not lst and len(err_rows) >= 3 and "重复" in err_text and "不存在的编码" in err_text,
          f"{t[:400]}")
    good = make_xlsx([["门店编码", "基准价"], [codes[0], "100"], [codes[1], "120.5"], [codes[2], "80"]])
    status, t = upload(f"/gs/round/{round_id}/stores/import", admin, "list.xlsx", good, {"mode": "replace"}, in_qa)
    _, t2 = ub.call("GET", f"/gs/round/{round_id}/stores", admin, headers=in_qa)
    lst = data(t2) if isinstance(data(t2), list) else rows(t2)
    check("B7-3 名单导入成功", ub.body_code(t) == 200 and {r["storeCode"] for r in lst} == set(codes[:3]), f"{t[:120]} / {lst}")

    _, t = ub.call("POST", f"/gs/round/{round_id}/publish", admin, headers=in_qa)
    check("B7-4 发布后按名单生成任务", ub.body_code(t) == 200 and (data(t) or {}).get("taskCount") == 3, t[:160])
    _, t = ub.call("POST", f"/gs/round/{round_id}/publish", admin, headers=in_qa)
    check("B7-5 不能重复发布", ub.body_code(t) != 200, t[:120])

    def tasks():
        _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={round_id}", admin, headers=in_qa)
        return rows(t)
    ts = tasks()
    t0 = [x for x in ts if x["storeCode"] == codes[0]][0]
    check("B7-6 任务带门店快照与基准价，初始为待分配", t0.get("address") == "原地址" and float(t0.get("finalPrice")) == 100
          and t0.get("status") == "unassigned", str(t0)[:200])

    store0 = [r for r in rows(ub.call("GET", f"/gs/store/list?pageNum=1&pageSize=10&storeCode={codes[0]}", admin, headers=in_qa)[1])][0]
    ub.call("PUT", "/gs/store", admin, {**{k: store0[k] for k in ("storeId", "storeCode", "storeName", "city")},
                                        "address": "新地址"}, headers=in_qa)
    t0b = [x for x in tasks() if x["storeCode"] == codes[0]][0]
    check("B7-7 改门店资料不影响已发布的任务", t0b.get("address") == "原地址", str(t0b)[:160])

    store3 = rows(ub.call("GET", f"/gs/store/list?pageNum=1&pageSize=10&storeCode={codes[3]}", admin, headers=in_qa)[1])[0]
    _, t = ub.call("POST", f"/gs/round/{round_id}/stores", admin, {"items": [{"storeId": store3["storeId"], "basePrice": 90}]}, headers=in_qa)
    check("B7-8 执行中可以增补门店并直接生成任务", ub.body_code(t) == 200 and len(tasks()) == 4, t[:160])
    _, t = ub.call("POST", f"/gs/round/{round_id}/stores", admin, {"items": [{"storeId": store3["storeId"], "basePrice": 90}]}, headers=in_qa)
    check("B7-9 同一轮同一门店不能重复", ub.body_code(t) != 200 and len(tasks()) == 4, t[:160])

    _, t = ub.call("POST", f"/gs/task/{t0['taskId']}/price", admin, {"newPrice": 130, "reason": "偏远"}, headers=in_qa)
    d = data(t) or {}
    check("B7-10 上调恰好 30% 直接生效", d.get("applied") is True, t[:160])
    t1 = [x for x in tasks() if x["storeCode"] == codes[1]][0]
    _, t = ub.call("POST", f"/gs/task/{t1['taskId']}/price", admin, {"newPrice": 200, "reason": "节假日"}, headers=in_qa)
    d = data(t) or {}
    t1b = [x for x in tasks() if x["taskId"] == t1["taskId"]][0]
    check("B7-11 超过审批比例进入审批，价格暂不变", d.get("applied") is False and float(t1b["finalPrice"]) == 120.5, t[:160])
    _, t = ub.call("POST", f"/gs/task/{t1['taskId']}/price", admin, {"newPrice": 210, "reason": "再调"}, headers=in_qa)
    check("B7-12 同一任务同时只能有一条待审批", ub.body_code(t) != 200, t[:160])
    pending_scope = f"roundId={round_id}&storeCode={codes[1]}"
    _, count = ub.call("GET", f"/gs/task/pending-price-count?{pending_scope}", admin, headers=in_qa)
    _, pending = ub.call("GET", f"/gs/task/list?pendingPriceApproval=true&{pending_scope}", admin, headers=in_qa)
    check("B7-13a 平台超管能筛出本人提交的调价", str(data(count)) == "1"
          and [x["taskId"] for x in rows(pending)] == [t1["taskId"]], pending[:160])
    _, t_self = ub.call("POST", f"/gs/task/price/{d.get('adjustId')}/approve", admin, {"remark": "超管通过"}, headers=in_qa)
    _, count = ub.call("GET", f"/gs/task/pending-price-count?{pending_scope}", admin, headers=in_qa)
    check("B7-13b 超管自批后价格生效并退出待办", ub.body_code(t_self) == 200 and str(data(count)) == "0"
          and any(x["taskId"] == t1["taskId"] and float(x["finalPrice"]) == 200 for x in tasks()), t_self[:160])
    _, t = ub.call("POST", f"/gs/task/{t1['taskId']}/price", admin, {"newPrice": 220, "reason": "临时调整"}, headers=in_qa)
    d = data(t) or {}
    _, t_self = ub.call("POST", f"/gs/task/price/{d.get('adjustId')}/reject", admin, {"remark": "超管驳回"}, headers=in_qa)
    check("B7-13c 超管驳回本人申请后保留原价", ub.body_code(t_self) == 200
          and any(x["taskId"] == t1["taskId"] and float(x["finalPrice"]) == 200 for x in tasks()), t_self[:160])
    _, t = ub.call("POST", f"/gs/task/{t1['taskId']}/price", admin, {"newPrice": 215, "reason": "另人复核"}, headers=in_qa)
    d = data(t) or {}
    _, t = ub.call("POST", f"/gs/task/price/{d.get('adjustId')}/approve", approver_token(admin), {"remark": "同意"}, headers=in_qa)
    t1c = [x for x in tasks() if x["taskId"] == t1["taskId"]][0]
    check("B7-13 另一位员工审批通过后价格生效", ub.body_code(t) == 200 and float(t1c["finalPrice"]) == 215, t[:160])

    _, t = ub.call("POST", f"/gs/task/{t0['taskId']}/withdraw", admin, {"reason": "无承接人"}, headers=in_qa)
    check("B7-14 待分配的任务不能撤回（状态机）", ub.body_code(t) != 200, t[:160])
    _, t = ub.call("POST", f"/gs/task/{t0['taskId']}/cancel", admin, {"reason": ""}, headers=in_qa)
    check("B7-15 取消必须填原因", ub.body_code(t) != 200, t[:160])
    _, t = ub.call("POST", f"/gs/task/{t0['taskId']}/cancel", admin, {"reason": "门店停业"}, headers=in_qa)
    _, t2 = ub.call("GET", f"/gs/task/{t0['taskId']}", admin, headers=in_qa)
    det = data(t2) or {}
    check("B7-16 取消任务并留审计日志", ub.body_code(t) == 200 and det.get("status") == "cancelled"
          and any(l.get("reason") == "门店停业" for l in det.get("auditLogs", [])), t2[:300])

    _, t = ub.call("DELETE", f"/gs/store/{store0['storeId']}", admin, headers=in_qa)
    check("B7-17 被轮次使用过的门店不能删除", ub.body_code(t) != 200, t[:160])

    _, t = ub.call("PUT", f"/gs/round/{round_id}/finish", admin, headers=in_qa)
    check("B7-18 执行中的轮次不能直接完结", ub.body_code(t) != 200, t[:120])
    _, t = ub.call("PUT", f"/gs/round/{round_id}/closing", admin, headers=in_qa)
    _, t2 = ub.call("PUT", f"/gs/round/{round_id}/finish", admin, headers=in_qa)
    check("B7-19 有未放行的任务时不能完结", ub.body_code(t) == 200 and ub.body_code(t2) != 200, f"{t[:80]} / {t2[:120]}")

    ub.call("PUT", "/gs/config", admin, {"auditSteps": [{"key": "ck", "name": "CK 评分", "passTo": "release", "returnTo": ["visitor"]}],
                                         "reminderHoursEnabled": True, "reminderHours": 48, "reminderDaysEnabled": False,
                                         "reminderDays": 7, "qcSampleRate": 50, "priceApprovalRatio": 10,
                                         "repeatLimitMonths": 6, "appealWindowDays": 7}, headers=in_qa)
    t2x = [x for x in tasks() if x["storeCode"] == codes[2]][0]
    _, t = ub.call("POST", f"/gs/task/{t2x['taskId']}/price", admin, {"newPrice": 100, "reason": "上调 25%"}, headers=in_qa)
    check("B7-20 改配置不影响已发布轮次（仍按发布时的 30% 审批比例）", (data(t) or {}).get("applied") is True, t[:160])

    full = {"reminderHoursEnabled": True, "reminderHours": 72, "reminderDaysEnabled": True, "reminderDays": 7,
            "qcSampleRate": 20, "priceApprovalRatio": 30, "repeatLimitMonths": 6, "appealWindowDays": 7}
    _, t = ub.call("PUT", "/gs/config", admin, {**full, "auditSteps": [{"key": "a", "name": "甲", "passTo": "b", "returnTo": []},
                                                                      {"key": "b", "name": "乙", "passTo": "a", "returnTo": []}]}, headers=in_qa)
    msg = parse(t).get("msg") or ""
    # 其余字段都合法，被拒只能是因为成环（以前的写法缺必填字段，被参数校验拦下，是假阳性）
    check("B7-21 审核步骤不能成环", ub.body_code(t) != 200 and ("环" in msg or "放行" in msg), t[:160])
    _, t = ub.call("PUT", "/gs/config", admin, {**full, "auditSteps": [{"key": "ck", "name": "CK 评分", "passTo": "release", "returnTo": ["visitor"]}]}, headers=in_qa)
    check("B7-21b 合法的单步配置可以保存（对照）", ub.body_code(t) == 200, t[:160])

    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={round_id}", admin, headers=in_other)
    check("B7-22 其他租户看不到这些任务", not rows(t), t[:120])
    t3x = [x for x in tasks() if x["storeCode"] == codes[3]][0]
    _, t = ub.call("GET", f"/gs/task/{t3x['taskId']}", admin, headers=in_other)
    check("B7-22b 其他租户用编号也取不到任务详情", ub.body_code(t) != 200 or not data(t), t[:120])
    _, t = ub.call("POST", f"/gs/task/{t3x['taskId']}/cancel", admin, {"reason": "越权取消"}, headers=in_other)
    t3y = [x for x in tasks() if x["taskId"] == t3x["taskId"]][0]
    check("B7-22c 其他租户用编号也不能取消任务", ub.body_code(t) != 200 and t3y["status"] != "cancelled", t[:120])
    vtoken, _ = visitor_login("visitor_password", QA_VISITOR_MOBILE, QA_PASSWORD)
    status, t = vcall("GET", "/gs/task/list?pageNum=1&pageSize=10", vtoken)
    check("B7-23 访问员不能调任务管理接口", denied(status, t), f"HTTP {status} {t[:100]}")

    # 并发：发布与追加名单同时发生，结束后任务数必须等于名单店数
    import threading
    extra = [f"C{tag}{i}" for i in range(6)]
    for c in extra:
        ub.call("POST", "/gs/store", admin, {"storeCode": c, "storeName": f"并发门店{c}", "city": "杭州"}, headers=in_qa)
    _, t = ub.call("POST", "/gs/round", admin, {"projectId": project_id, "roundName": f"QA并发轮{tag}", "versionId": version_id,
                                               "startDate": "2026-12-15", "endDate": "2027-01-15", "admissionRequired": False}, headers=in_qa)
    rid = data(t)
    upload(f"/gs/round/{rid}/stores/import", admin, "a.xlsx", make_xlsx([["门店编码", "基准价"]] + [[c, "50"] for c in extra[:3]]),
           {"mode": "replace"}, in_qa)
    more = make_xlsx([["门店编码", "基准价"]] + [[c, "60"] for c in extra[3:]])
    results = {}
    def do_publish():
        results["publish"] = ub.call("POST", f"/gs/round/{rid}/publish", admin, headers=in_qa)
    def do_import():
        results["import"] = upload(f"/gs/round/{rid}/stores/import", admin, "b.xlsx", more, {"mode": "append"}, in_qa)
    ths = [threading.Thread(target=do_publish), threading.Thread(target=do_import)]
    for th in ths:
        th.start()
    for th in ths:
        th.join()
    _, t = ub.call("GET", f"/gs/round/{rid}/stores", admin, headers=in_qa)
    store_n = len(data(t) if isinstance(data(t), list) else rows(t))
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    task_n = len(rows(t))
    check("B7-24 发布与追加名单并发时，任务数等于名单店数", task_n == store_n and task_n in (3, 6),
          f"名单 {store_n}、任务 {task_n}；publish {results['publish'][1][:80]} / import {results['import'][1][:80]}")

    # 并发：调价（进审批）与取消同时发生，已取消的任务上不能留下待审批调价
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    victim = rows(t)[0]
    def do_price():
        results["price"] = ub.call("POST", f"/gs/task/{victim['taskId']}/price", admin, {"newPrice": 500, "reason": "并发调价"}, headers=in_qa)
    def do_cancel():
        results["cancel"] = ub.call("POST", f"/gs/task/{victim['taskId']}/cancel", admin, {"reason": "并发取消"}, headers=in_qa)
    ths = [threading.Thread(target=do_price), threading.Thread(target=do_cancel)]
    for th in ths:
        th.start()
    for th in ths:
        th.join()
    _, t = ub.call("GET", f"/gs/task/{victim['taskId']}", admin, headers=in_qa)
    det = data(t) or {}
    pending = [a for a in det.get("priceAdjusts", []) if a.get("status") == "pending"]
    check("B7-25 调价与取消并发后，已取消的任务上没有待审批调价", det.get("status") == "cancelled" and not pending,
          f"{det.get('status')} pending={pending}")


# ---------------------------------------------------------------- B8

import subprocess  # noqa: E402
import tempfile  # noqa: E402


def dev_sql(query):
    """在开发库 mystery-local 执行一条 SQL（只用于把时间调到过去以触发定时任务），返回输出文本"""
    props = {}
    for line in open(os.path.expanduser("~/.mystery/dev.properties"), encoding="utf-8"):
        if "=" in line and not line.lstrip().startswith("#"):
            k, v = line.strip().split("=", 1)
            props[k] = v
    if "mystery-local" not in props.get("DB_URL", ""):
        sys.exit("dev.properties 的 DB_URL 不是 mystery-local，拒绝执行")
    with tempfile.NamedTemporaryFile("w", suffix=".env", delete=False) as f:
        for k in ("DB_URL", "DB_USERNAME", "DB_PASSWORD"):
            f.write(f"{k}='{props[k]}'\n")
        env_path = f.name
    try:
        root = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
        out = subprocess.run([os.path.join(root, "script/local/run-sql.sh"), env_path, "--query", query],
                             capture_output=True, text=True, timeout=60)
        return out.stdout + out.stderr
    finally:
        os.unlink(env_path)


def verified_visitor(admin):
    mobile, token = new_visitor()
    submit_auth(token, random_id_card())
    v = find_visitor(admin, mobile)
    ub.call("POST", f"/gs/visitor/{v['visitorId']}/approve", admin)
    return mobile, token, v["visitorId"]


def b8():
    """邀请、派店、准入、开放规则、过期与提醒任务、跨租户。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    other_tid = ensure_tenant(admin, "qaiso2", "QA隔离测试租户二")
    in_other = {"X-Tenant-Dynamic": other_tid}
    tag = str(random.randint(100000, 999999))

    def make_round(headers, admission):
        project_id, version_id = published_questionnaire(admin, headers, tag + ("A" if headers is in_qa else "B"))
        codes = [f"D{tag}{i}{'a' if headers is in_qa else 'b'}" for i in range(3)]
        for c in codes:
            ub.call("POST", "/gs/store", admin, {"storeCode": c, "storeName": f"派店门店{c}", "city": "苏州", "address": "派店路 8 号"}, headers=headers)
        _, t = ub.call("POST", "/gs/round", admin, {"projectId": project_id, "roundName": f"QA派店轮{tag}", "versionId": version_id,
                                                   "startDate": "2026-12-15", "endDate": "2027-01-15", "admissionRequired": admission}, headers=headers)
        rid = data(t)
        upload(f"/gs/round/{rid}/stores/import", admin, "l.xlsx", make_xlsx([["门店编码", "基准价"]] + [[c, "100"] for c in codes]),
               {"mode": "replace"}, headers)
        ub.call("POST", f"/gs/round/{rid}/publish", admin, headers=headers)
        _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=headers)
        return rid, sorted(rows(t), key=lambda x: x["storeCode"])

    rid, tasks = make_round(in_qa, True)
    mobile_a, token_a, va = verified_visitor(admin)
    mobile_b, token_b = new_visitor()
    vb = find_visitor(admin, mobile_b)["visitorId"]
    mobile_c, token_c, vc = verified_visitor(admin)
    tk1, tk2 = tasks[0], tasks[1]

    _, t = ub.call("GET", f"/gs/dispatch/candidates?taskId={tk1['taskId']}&pageNum=1&pageSize=200&keyword={mobile_a}", admin, headers=in_qa)
    cand = [r for r in rows(t) if str(r.get("visitorId")) == str(va)]
    check("B8-1 候选人列表带统计与重复限制标记", cand and "repeatBlocked" in cand[0] and "*" in (cand[0].get("mobile") or ""), t[:200])

    _, t = ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tk1["taskId"], "visitorIds": [va, vb, vc]}, headers=in_qa)
    res = data(t) or []
    check("B8-2 向三位访问员发出邀请", len(res) == 3 and all(r.get("success") for r in res), t[:200])
    _, t = ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tk1["taskId"], "visitorIds": [va]}, headers=in_qa)
    check("B8-3 同一任务不能重复邀请同一访问员", not all(r.get("success") for r in (data(t) or [{"success": False}])), t[:160])
    _, t = ub.call("GET", f"/gs/mail/list?pageNum=1&pageSize=50&bizType=invitation", admin, headers=in_qa)
    check("B8-4 邀请邮件写入邮件记录（开发环境为模拟发送）", any(r.get("status") == "mocked" for r in rows(t)), t[:200])

    def my_invitations(token):
        _, t = vcall("GET", "/gs/m/invitations", token)
        return data(t) or []
    inv_a = [i for i in my_invitations(token_a) if i.get("storeName") == tk1["storeName"]]
    check("B8-5 访问员看到邀请，含门店地址与单价", inv_a and inv_a[0].get("storeAddress") == "派店路 8 号"
          and inv_a[0].get("status") == "sent", str(inv_a)[:200])
    inv_b = [i for i in my_invitations(token_b) if i.get("storeName") == tk1["storeName"]][0]
    status, t = vcall("POST", f"/gs/m/invitations/{inv_a[0]['invitationId']}/accept", token_c)
    still = [i for i in my_invitations(token_a) if i["invitationId"] == inv_a[0]["invitationId"]]
    check("B8-6 不能处理别人的邀请（被拒，且原邀请状态不变）", ub.body_code(t) != 200 and still and still[0]["status"] == "sent",
          f"{t[:120]} / {str(still)[:80]}")
    _, t = vcall("POST", f"/gs/m/invitations/{inv_b['invitationId']}/reject", token_b)
    _, t2 = vcall("POST", f"/gs/m/invitations/{inv_a[0]['invitationId']}/accept", token_a)
    check("B8-7 访问员拒绝与接受", ub.body_code(t) == 200 and ub.body_code(t2) == 200, f"{t[:80]} / {t2[:80]}")

    _, t = ub.call("GET", f"/gs/dispatch/invitations?taskId={tk1['taskId']}", admin, headers=in_qa)
    invs = {str(i["visitorId"]): i for i in (data(t) or [])}
    _, t = ub.call("POST", f"/gs/dispatch/invitations/{invs[str(va)]['invitationId']}/select", admin, headers=in_qa)
    _, t2 = ub.call("GET", f"/gs/dispatch/invitations?taskId={tk1['taskId']}", admin, headers=in_qa)
    after = {str(i["visitorId"]): i["status"] for i in (data(t2) or [])}
    check("B8-8 确认承接人：选中者 selected，其他有效邀请 unselected，拒绝的保持不变",
          ub.body_code(t) == 200 and after.get(str(va)) == "selected" and after.get(str(vc)) == "unselected"
          and after.get(str(vb)) == "rejected", f"{t[:80]} / {after}")
    _, t = ub.call("GET", f"/gs/task/{tk1['taskId']}", admin, headers=in_qa)
    check("B8-9 要求准入时，已认证的承接人停在待准入", (data(t) or {}).get("status") == "gated", t[:160])
    ub.call("POST", "/gs/dispatch/admissions", admin, {"roundId": rid, "visitorId": va}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/task/{tk1['taskId']}", admin, headers=in_qa)
    d1 = data(t) or {}
    check("B8-10 标记准入后进入待执行并开始计时", d1.get("status") == "ready" and d1.get("readyTime"), t[:200])

    _, t = ub.call("GET", f"/gs/dispatch/candidates?taskId={tk2['taskId']}&pageNum=1&pageSize=200&keyword={mobile_a}", admin, headers=in_qa)
    cand = [r for r in rows(t) if str(r.get("visitorId")) == str(va)]
    _, t2r = ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tk2["taskId"], "visitorIds": [va]}, headers=in_qa)
    check("B8-11 已承接本项目的访问员在重复限制期内不能再被邀请", cand and cand[0].get("repeatBlocked") is True
          and not (data(t2r) or [{}])[0].get("success"), f"{str(cand)[:120]} / {t2r[:120]}")

    # 未认证的承接人：标记准入也停在待准入，审核通过后自动推进
    ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tk2["taskId"], "visitorIds": [vb]}, headers=in_qa)
    inv = [i for i in my_invitations(token_b) if i.get("storeName") == tk2["storeName"]][0]
    vcall("POST", f"/gs/m/invitations/{inv['invitationId']}/accept", token_b)
    _, t = ub.call("GET", f"/gs/dispatch/invitations?taskId={tk2['taskId']}", admin, headers=in_qa)
    ib = [i for i in (data(t) or []) if str(i["visitorId"]) == str(vb)][0]
    ub.call("POST", f"/gs/dispatch/invitations/{ib['invitationId']}/select", admin, headers=in_qa)
    ub.call("POST", "/gs/dispatch/admissions", admin, {"roundId": rid, "visitorId": vb}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/task/{tk2['taskId']}", admin, headers=in_qa)
    gated = (data(t) or {}).get("status")
    submit_auth(token_b, random_id_card())
    ub.call("POST", f"/gs/visitor/{vb}/approve", admin)
    _, t = ub.call("GET", f"/gs/task/{tk2['taskId']}", admin, headers=in_qa)
    check("B8-12 未认证的承接人停在待准入，审核通过后自动进入待执行", gated == "gated" and (data(t) or {}).get("status") == "ready",
          f"{gated} -> {(data(t) or {}).get('status')}")

    # 过期：把一条邀请的过期时间调到过去，手工触发定时任务
    tk3 = tasks[2]
    ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tk3["taskId"], "visitorIds": [vc]}, headers=in_qa)
    dev_sql(f"update gs_invitation set expire_time = now() - interval '1 minute' where task_id = {tk3['taskId']} and status = 'sent'")
    _, t = ub.call("POST", "/gs/dispatch/jobs/run", admin, headers=in_qa)
    _, t2 = ub.call("GET", f"/gs/dispatch/invitations?taskId={tk3['taskId']}", admin, headers=in_qa)
    check("B8-13 定时任务把过期的邀请转为已过期", any(i["status"] == "expired" for i in (data(t2) or [])), f"{t[:120]} / {t2[:160]}")
    inv = [i for i in my_invitations(token_c) if i.get("storeName") == tk3["storeName"]][0]
    _, t = vcall("POST", f"/gs/m/invitations/{inv['invitationId']}/accept", token_c)
    check("B8-14 已过期的邀请不能接受", ub.body_code(t) != 200, t[:120])

    # 并发：确认承接人与标记准入同时发生，结束后任务必须进入待执行，不能卡在待准入
    import threading
    _, _, vd = verified_visitor(admin)
    ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tk3["taskId"], "visitorIds": [vd]}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/dispatch/invitations?taskId={tk3['taskId']}", admin, headers=in_qa)
    inv_d = [i for i in (data(t) or []) if str(i["visitorId"]) == str(vd)][0]
    dev_sql(f"update gs_invitation set status = 'accepted', respond_time = now() where invitation_id = {inv_d['invitationId']}")
    res = {}
    ths = [threading.Thread(target=lambda: res.__setitem__("s", ub.call("POST", f"/gs/dispatch/invitations/{inv_d['invitationId']}/select", admin, headers=in_qa))),
           threading.Thread(target=lambda: res.__setitem__("a", ub.call("POST", "/gs/dispatch/admissions", admin, {"roundId": rid, "visitorId": vd}, headers=in_qa)))]
    for th in ths:
        th.start()
    for th in ths:
        th.join()
    _, t = ub.call("GET", f"/gs/task/{tk3['taskId']}", admin, headers=in_qa)
    check("B8-23 确认承接人与标记准入并发后任务进入待执行", (data(t) or {}).get("status") == "ready",
          f"{(data(t) or {}).get('status')} / {res['s'][1][:80]} / {res['a'][1][:80]}")

    # 提醒：把待执行任务的计时起点调到 73 小时前，触发两次只提醒一次
    dev_sql(f"update gs_task set ready_time = now() - interval '73 hours' where task_id = {tk1['taskId']}")
    ub.call("POST", "/gs/dispatch/jobs/run", admin, headers=in_qa)
    ub.call("POST", "/gs/dispatch/jobs/run", admin, headers=in_qa)
    _, t = ub.call("GET", f"/gs/mail/list?pageNum=1&pageSize=100&bizType=reminder", admin, headers=in_qa)
    reminded = [r for r in rows(t) if str(r.get("bizId")) == str(tk1["taskId"])]
    check("B8-15 待执行超过 72 小时发提醒，同一计时周期只发一次", len(reminded) == 1, f"{len(reminded)} {t[:160]}")
    ub.call("POST", f"/gs/task/{tk1['taskId']}/withdraw", admin, {"reason": "重新派店"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/task/{tk1['taskId']}", admin, headers=in_qa)
    check("B8-16 撤回后任务回到待分配、承接人清空", (data(t) or {}).get("status") == "unassigned"
          and not (data(t) or {}).get("visitorId"), t[:160])

    # 取消任务撤销有效邀请
    ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tk1["taskId"], "visitorIds": [vc]}, headers=in_qa)
    ub.call("POST", f"/gs/task/{tk1['taskId']}/cancel", admin, {"reason": "门店装修"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/dispatch/invitations?taskId={tk1['taskId']}", admin, headers=in_qa)
    check("B8-17 取消任务后其有效邀请被撤销", all(i["status"] not in ("sent", "accepted") for i in (data(t) or [])), t[:200])

    # 跨租户：同一访问员在另一租户也收到邀请，两边都能看到，且能在所属租户处理
    rid2, tasks2 = make_round(in_other, False)
    ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tasks2[0]["taskId"], "visitorIds": [vc]}, headers=in_other)
    mine = my_invitations(token_c)
    tenants = {i.get("tenantName") for i in mine}
    other_inv = [i for i in mine if i.get("storeName") == tasks2[0]["storeName"]]
    check("B8-18 访问员能同时看到两个品牌的邀请", len(tenants) >= 2 and other_inv, str(tenants))
    _, t = vcall("POST", f"/gs/m/invitations/{other_inv[0]['invitationId']}/accept", token_c)
    _, t2 = ub.call("GET", f"/gs/dispatch/invitations?taskId={tasks2[0]['taskId']}", admin, headers=in_other)
    check("B8-19 在所属租户里接受成功", ub.body_code(t) == 200 and any(i["status"] == "accepted" for i in (data(t2) or [])), f"{t[:100]} / {t2[:120]}")
    # 在 qaiso 租户里查访问员 C 的全部邀请：只应有 qaiso 的，不应混入 qaiso2 那条
    qa_invs = []
    for tk in tasks:
        _, t = ub.call("GET", f"/gs/dispatch/invitations?taskId={tk['taskId']}", admin, headers=in_qa)
        qa_invs += data(t) or []
    other_id = str(other_inv[0]["invitationId"])
    _, t = ub.call("POST", f"/gs/dispatch/invitations/{other_id}/revoke", admin, headers=in_qa)
    _, t2 = ub.call("GET", f"/gs/dispatch/invitations?taskId={tasks2[0]['taskId']}", admin, headers=in_other)
    check("B8-20 其他租户看不到、也不能按编号撤销这条邀请",
          other_id not in {str(i["invitationId"]) for i in qa_invs} and ub.body_code(t) != 200
          and any(str(i["invitationId"]) == other_id and i["status"] == "accepted" for i in (data(t2) or [])),
          f"{t[:100]} / {t2[:120]}")

    # 收尾中不能发新邀请
    ub.call("PUT", f"/gs/round/{rid2}/closing", admin, headers=in_other)
    _, t = ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": tasks2[1]["taskId"], "visitorIds": [va]}, headers=in_other)
    res = data(t) or []
    check("B8-21 收尾中的轮次不能发新邀请", ub.body_code(t) != 200 or not any(r.get("success") for r in res), t[:160])

    status, t = vcall("GET", f"/gs/dispatch/candidates?taskId={tk2['taskId']}&pageNum=1&pageSize=10", token_a)
    check("B8-22 访问员不能调派店接口", denied(status, t), f"HTTP {status} {t[:100]}")


# ---------------------------------------------------------------- B9

PNG_HEAD = b"\x89PNG\r\n\x1a\n"


def fill_schema():
    """迎宾（单选必填带跳转、多选必填会被跳过）、陈列（评分必填、图片附件必传、对访问员隐藏的 CK 题）"""
    return [
        {"type": "gsModule", "field": "m_welcome", "title": "迎宾", "children": [
            {"type": "radio", "field": "q_greet", "title": "是否主动问候",
             "options": [{"label": "是", "value": "o1", "score": 10}, {"label": "否", "value": "o2", "score": 0}],
             "gs": {"kind": "single", "score": 10, "weight": 1, "required": True, "scoreSource": "visitor",
                    "jumps": {"o2": "q_rate"}}},
            {"type": "checkbox", "field": "q_words", "title": "使用了哪些礼貌用语",
             "options": [{"label": "您好", "value": "a", "score": 6}, {"label": "欢迎", "value": "b", "score": 6}],
             "gs": {"kind": "multi", "score": 10, "weight": 1, "required": True, "scoreSource": "visitor"}},
        ]},
        {"type": "gsModule", "field": "m_display", "title": "陈列", "children": [
            {"type": "rate", "field": "q_rate", "title": "整体整洁度",
             "gs": {"kind": "rating", "maxRating": 5, "score": 10, "weight": 2, "required": True, "scoreSource": "visitor"}},
            {"type": "gsAttachment", "field": "q_photo", "title": "门头照片",
             "gs": {"kind": "image", "score": 10, "weight": 1, "required": True, "scoreSource": "ck",
                    "attachmentFormats": ["jpg", "png"]}},
            {"type": "input", "field": "q_ck", "title": "内部核对项（CK 判定）",
             "gs": {"kind": "text", "score": 10, "weight": 1, "required": False, "scoreSource": "ck",
                    "hiddenFromVisitor": True}},
        ]},
    ]


def put_part(url, token, content):
    """按分片地址上传原始字节：相对地址（开发环境本地存储）带令牌，返回 (状态码, etag, 响应文本)"""
    h = {"Content-Type": "application/octet-stream"}
    if url.startswith("/"):
        h.update({"Authorization": "Bearer " + token, "clientid": VISITOR_CLIENT})
        url = ub.BASE + url
    req = urllib.request.Request(url, data=content, method="PUT", headers=h)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            text = r.read().decode()
            etag = r.headers.get("ETag") or ((json.loads(text or "{}").get("data") or {}).get("etag") if text else None)
            return r.status, etag, text
    except urllib.error.HTTPError as e:
        return e.code, None, e.read().decode(errors="replace")


def upload_attachment(token, task_id, question_key, name, content, ctype="image/png", stop_after=None, version_id=None):
    """完整走一遍分片上传；stop_after=N 时只传前 N 片就返回（用于续传）。返回 (attachmentId, complete 响应文本)"""
    _, t = vcall("POST", "/gs/m/attachments/init", token, {"taskId": task_id, "questionKey": question_key, "versionId": version_id,
                                                            "fileName": name, "fileSize": len(content), "contentType": ctype})
    d = data(t) or {}
    if not d.get("attachmentId"):
        return None, t
    aid, size, count = d["attachmentId"], int(d["partSize"]), int(d["partCount"])
    _, t = vcall("GET", f"/gs/m/attachments/{aid}", token)
    done = set((data(t) or {}).get("uploadedParts") or [])
    todo = [n for n in range(1, count + 1) if n not in done]
    if stop_after is not None:
        todo = todo[:stop_after]
    _, t = vcall("POST", f"/gs/m/attachments/{aid}/part-urls", token, {"partNumbers": todo})
    for item in data(t) or []:
        n = int(item["partNumber"])
        put_part(item["url"], token, content[(n - 1) * size: n * size])
    if stop_after is not None:
        return aid, ""
    _, t = vcall("GET", f"/gs/m/attachments/{aid}", token)
    # 合并用服务端列出的已传分片（含 etag 时用；否则重新上传取得 etag）
    parts = []
    _, urls = vcall("POST", f"/gs/m/attachments/{aid}/part-urls", token, {"partNumbers": list(range(1, count + 1))})
    for item in data(urls) or []:
        n = int(item["partNumber"])
        _, etag, _ = put_part(item["url"], token, content[(n - 1) * size: n * size])
        parts.append({"partNumber": n, "etag": etag})
    _, t = vcall("POST", f"/gs/m/attachments/{aid}/complete", token, {"parts": parts})
    return aid, t


def advance_response(token, task, key, version_id):
    return vcall("POST", f"/gs/m/tasks/{task['taskId']}/advance?versionId={version_id}&questionKey={key}", token)[1]


def answer_steps(token, task, **steps):
    """按预期路径逐题核对、保存和确认。None 只确认，附件传入 (文件名, 内容, MIME 类型)。"""
    for key, value in steps.items():
        _, t = vcall("GET", f"/gs/m/tasks/{task['taskId']}/questionnaire", token)
        page = data(t) or {}
        keys = [q.get("questionKey") for q in page.get("questions") or []]
        if ub.body_code(t) != 200 or keys != [key] or not page.get("versionId") or page.get("finished"):
            sys.exit(f"任务 {task['taskId']} 应只下发 {key}，实际为 {keys}，{parse(t).get('msg')}")
        if isinstance(value, tuple):
            aid, t = upload_attachment(token, task["taskId"], key, *value, version_id=page["versionId"])
            if not aid or ub.body_code(t) != 200 or (data(t) or {}).get("status") != "saved":
                sys.exit(f"{key} 上传失败：{t[:160]}")
        elif value is not None:
            _, t = vcall("PUT", f"/gs/m/tasks/{task['taskId']}/answers", token,
                         {"versionId": page["versionId"], "items": [
                             {"questionKey": key, "value": value, "clientTime": int(time.time() * 1000)}]})
            if ub.body_code(t) != 200 or (data(t) or {}).get("saved") != [key]:
                sys.exit(f"{key} 未保存：{t[:160]}")
        t = advance_response(token, task, key, page["versionId"])
        if ub.body_code(t) != 200:
            sys.exit(f"{key} 确认失败：{t[:160]}")


def submit_finished(token, task):
    """交卷前确认所有题已锁定，接口也不再下发任何题目。"""
    _, t = vcall("GET", f"/gs/m/tasks/{task['taskId']}/questionnaire", token)
    page = data(t) or {}
    if (ub.body_code(t) != 200 or page.get("finished") is not True or not page.get("versionId")
            or page.get("questions") or page.get("modules") or page.get("renderSchema")):
        sys.exit(f"任务 {task['taskId']} 未进入待交卷状态：{t[:160]}")
    return vcall("POST", f"/gs/m/tasks/{task['taskId']}/submit?versionId={page['versionId']}", token)[1]


def b9():
    """访问员填写：问卷下发与过滤、即时保存、附件分片与续传、提交初检、收尾与补正、越权与撤回。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    tag = str(random.randint(100000, 999999))

    # 审核配置会被其他批次的检查改掉（B7 存过单步配置），这里显式设为默认两步，保证提交后进入评分中
    ub.call("PUT", "/gs/config", admin, {**CONFIG_BASE, "auditSteps": STEPS_TWO, "qcSampleRate": 20}, headers=in_qa)
    ub.call("POST", "/gs/project", admin, {"projectName": f"QA填写{tag}"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA填写{tag}", admin, headers=in_qa)
    project_id = rows(t)[0]["projectId"]
    _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": project_id, "questionnaireName": f"QA填写问卷{tag}",
                                                       "scoreMode": "pass_rate", "schema": fill_schema()}, headers=in_qa)
    qid = data(t)
    ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin, {"answers": {"q_greet": "o1", "q_words": ["a"], "q_rate": 3, "q_photo": 8}}, headers=in_qa)
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    version_id = (data(t) or {}).get("versionId")
    if not version_id:
        sys.exit(f"带附件题的问卷发布失败：{t[:300]}")
    codes = [f"F{tag}{i}" for i in range(4)]
    for c in codes:
        ub.call("POST", "/gs/store", admin, {"storeCode": c, "storeName": f"填写门店{c}", "city": "南京", "address": "填写路 1 号"}, headers=in_qa)
    _, t = ub.call("POST", "/gs/round", admin, {"projectId": project_id, "roundName": f"QA填写轮{tag}", "versionId": version_id,
                                               "startDate": "2026-12-15", "endDate": "2027-01-15", "admissionRequired": True}, headers=in_qa)
    rid = data(t)
    upload(f"/gs/round/{rid}/stores/import", admin, "l.xlsx", make_xlsx([["门店编码", "基准价"]] + [[c, "100"] for c in codes]),
           {"mode": "replace"}, in_qa)
    ub.call("POST", f"/gs/round/{rid}/publish", admin, headers=in_qa)
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    tasks = sorted(rows(t), key=lambda x: x["storeCode"])

    def assign(task, vid, token, admit=True):
        ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": task["taskId"], "visitorIds": [vid]}, headers=in_qa)
        _, t = vcall("GET", "/gs/m/invitations", token)
        inv = [i for i in (data(t) or []) if str(i.get("taskId")) == str(task["taskId"]) and i["status"] == "sent"][0]
        vcall("POST", f"/gs/m/invitations/{inv['invitationId']}/accept", token)
        ub.call("POST", f"/gs/dispatch/invitations/{inv['invitationId']}/select", admin, headers=in_qa)
        if admit:
            ub.call("POST", "/gs/dispatch/admissions", admin, {"roundId": rid, "visitorId": vid}, headers=in_qa)

    def task_status(task):
        _, t = ub.call("GET", f"/gs/task/{task['taskId']}", admin, headers=in_qa)
        return (data(t) or {}).get("status")

    def save(token, task, items, ts=None):
        ts = ts or int(time.time() * 1000)
        return vcall("PUT", f"/gs/m/tasks/{task['taskId']}/answers", token,
                     {"versionId": version_id, "items": [{"questionKey": k, "value": v, "clientTime": ts} for k, v in items.items()]})[1]

    def sheet(token, task):
        _, t = vcall("GET", f"/gs/m/tasks/{task['taskId']}/sheet", token)
        return data(t) or {}, t

    _, token_a, va = verified_visitor(admin)
    _, token_b, vb = verified_visitor(admin)
    ta, tb, tc, td = tasks
    assign(ta, va, token_a, admit=False)
    _, t = vcall("GET", f"/gs/m/tasks/{ta['taskId']}/questionnaire", token_a)
    check("B9-1 待准入时不下发问卷结构", ub.body_code(t) != 200 and "q_greet" not in t, t[:120])
    ub.call("POST", "/gs/dispatch/admissions", admin, {"roundId": rid, "visitorId": va}, headers=in_qa)
    _, t = vcall("GET", f"/gs/m/tasks/{ta['taskId']}/questionnaire", token_a)
    q = data(t) or {}
    keys = [x.get("questionKey") for x in q.get("questions", [])]
    leaked = [w for w in ('"score"', "scoreSource", '"weight"', "hiddenFromClient", "q_ck", "q_words", "q_rate", "q_photo") if w in t]
    check("B9-2 只下发首题，不泄露后续题、跳转目标、隐藏题和判分设置",
          ub.body_code(t) == 200 and keys == ["q_greet"] and not leaked, f"keys={keys} leaked={leaked}")
    _, t = vcall("GET", "/gs/m/tasks", token_a)
    mine = [x for x in (data(t) or []) if str(x["taskId"]) == str(ta["taskId"])]
    check("B9-4 访问员任务列表带门店与状态", mine and mine[0].get("visitorStatus") == "ready" and mine[0].get("address") == "填写路 1 号",
          str(mine)[:200])

    t = save(token_a, ta, {"q_greet": "o1"})
    check("B9-5 第一次保存后任务转为执行中", ub.body_code(t) == 200 and task_status(ta) == "doing", t[:120])
    invalid = save(token_a, ta, {"q_greet": "zz"})
    t = save(token_a, ta, {"q_greet": "o2", "q_rate": 4, "q_ck": "越权写隐藏题", "q_words": ["a"]})
    res = data(t) or {}
    rejected = {r.get("questionKey") for r in res.get("rejected") or []}
    sh, _ = sheet(token_a, ta)
    check("B9-6 当前题可改答，非法选项、未来题和隐藏题均被拒绝",
          ub.body_code(t) == 200 and rejected == {"q_rate", "q_ck", "q_words"} and res.get("saved") == ["q_greet"]
          and (data(invalid) or {}).get("rejected") and (sh.get("answers", {}).get("q_greet") or {}).get("value") == "o2",
          f"{t[:200]}")
    _, early = vcall("POST", f"/gs/m/tasks/{ta['taskId']}/submit", token_a)
    future, _ = upload_attachment(token_a, ta["taskId"], "q_photo", "early.png", PNG_HEAD + b"x" * 100, stop_after=0)
    answer_steps(token_a, ta, q_greet=None)
    retry = advance_response(token_a, ta, "q_greet", version_id)
    locked = save(token_a, ta, {"q_greet": "o1"})
    sh, _ = sheet(token_a, ta)
    _, page = vcall("GET", f"/gs/m/tasks/{ta['taskId']}/questionnaire", token_a)
    check("B9-9 选否后直接进入评分题，不能回改、重复前进、提前上传或提前交卷",
          ub.body_code(early) != 200 and "q_photo" not in early and not future and ub.body_code(retry) != 200
          and (data(locked) or {}).get("rejected") and not sh.get("answers")
          and [q["questionKey"] for q in (data(page) or {}).get("questions", [])] == ["q_rate"], page[:160])
    empty = advance_response(token_a, ta, "q_rate", version_id)
    now = int(time.time() * 1000)
    save(token_a, ta, {"q_rate": 4}, now)
    t = save(token_a, ta, {"q_rate": 2}, now - 1000)
    skipped = (data(t) or {}).get("skipped") or []
    sh, _ = sheet(token_a, ta)
    check("B9-7 离线补传时旧的修改不覆盖新的，并返回服务端当前值", (sh.get("answers", {}).get("q_rate") or {}).get("value") in (4, "4")
          and skipped and str(skipped[0].get("serverValue")) == "4", f"{t[:160]}")
    answer_steps(token_a, ta, q_rate=None)
    missing_file = advance_response(token_a, ta, "q_photo", version_id)
    check("B9-8 未答必填题或未传必传附件时不能前进", ub.body_code(empty) != 200 and "回答" in empty
          and ub.body_code(missing_file) != 200 and "附件" in missing_file, f"{empty[:120]} / {missing_file[:120]}")
    _, t = vcall("GET", f"/gs/m/tasks/{ta['taskId']}/questionnaire", token_a)
    photo = (data(t) or {}).get("questions", [])
    check("B9-3 附件题带格式设置（题型白名单与题目设置的交集）", len(photo) == 1 and photo[0].get("questionKey") == "q_photo"
          and {"jpg", "png"} <= set(photo[0].get("attachment", {}).get("accept") or []) <= {"jpg", "jpeg", "png"}, str(photo)[:160])

    aid, t = upload_attachment(token_a, ta["taskId"], "q_photo", "a.exe", b"MZ" + b"0" * 100, "application/octet-stream")
    _, t2 = vcall("POST", "/gs/m/attachments/init", token_a, {"taskId": ta["taskId"], "questionKey": "q_photo", "fileName": "big.png",
                                                               "fileSize": 2 * 1024 ** 3 + 1, "contentType": "image/png"})
    check("B9-10 格式与大小不符的附件在初始化时被拒", aid is None and ub.body_code(t2) != 200, f"{t[:80]} / {t2[:80]}")
    aid, t = upload_attachment(token_a, ta["taskId"], "q_photo", "fake.png", b"hello, not a png" * 10)
    check("B9-11 文件头与扩展名不符时合并被拒", aid and ub.body_code(t) != 200, t[:120])

    big = PNG_HEAD + os.urandom(9 * 1024 * 1024)
    aid, _ = upload_attachment(token_a, ta["taskId"], "q_photo", "door.png", big, stop_after=1)
    _, t = vcall("GET", f"/gs/m/attachments/{aid}", token_a)
    first = (data(t) or {}).get("uploadedParts") or []
    aid2, t = upload_attachment(token_a, ta["taskId"], "q_photo", "door2.png", big)
    sh, _ = sheet(token_a, ta)
    saved = [x for x in (sh.get("attachments", {}).get("q_photo") or []) if x.get("status") == "saved"]
    check("B9-12 分片上传：传一半能查到已传分片，完整上传后保存", [int(x) for x in first] == [1] and ub.body_code(t) == 200 and saved,
          f"first={first} {t[:100]} saved={len(saved)}")

    # 访问员 B 对 A 的未完成附件传分片、读 A 的已保存附件内容
    pend, _ = upload_attachment(token_a, ta["taskId"], "q_photo", "pending.png", PNG_HEAD + b"p" * 300, stop_after=0)
    st5, _, t5 = put_part(f"/gs/m/attachments/{pend}/parts/1", token_b, PNG_HEAD + b"evil")
    _, t6 = vcall("GET", f"/gs/m/attachments/{aid2}/content", token_b)
    vcall("DELETE", f"/gs/m/attachments/{pend}", token_a)
    check("B9-13b 不能往别人的附件传分片、不能读别人的附件内容", ub.body_code(t5) != 200 and ub.body_code(t6) != 200
          and not t6.startswith("\x89PNG"), f"{st5} {t5[:60]} / {t6[:60]}")
    _, t = vcall("GET", f"/gs/m/tasks/{ta['taskId']}/sheet", token_b)
    t2 = save(token_b, ta, {"q_rate": 1})
    _, t3 = vcall("GET", f"/gs/m/attachments/{aid2}", token_b)
    _, t4 = vcall("DELETE", f"/gs/m/attachments/{aid2}", token_b)
    check("B9-13 访问员不能读写别人的答卷和附件", all(ub.body_code(x) != 200 or not data(x) for x in (t, t2, t3, t4))
          and all(ub.body_code(x) != 200 for x in (t2, t4)), f"{t[:60]} / {t2[:60]} / {t3[:60]} / {t4[:60]}")

    pending = advance_response(token_a, ta, "q_photo", version_id)
    _, cancelled = vcall("DELETE", f"/gs/m/attachments/{aid}", token_a)
    check("B9-13c 还有未传完的附件时不能锁题，可主动取消后继续",
          ub.body_code(pending) != 200 and "上传" in pending and ub.body_code(cancelled) == 200, pending[:120])
    answer_steps(token_a, ta, q_photo=None)
    _, old_link = vcall("GET", f"/gs/m/attachments/{aid2}/content", token_a)
    check("B9-13d 确认后旧预览链接失效", ub.body_code(old_link) not in (None, 200), old_link[:80])
    t = submit_finished(token_a, ta)
    check("B9-14 必填齐全后提交成功，任务转为评分中", ub.body_code(t) == 200 and task_status(ta) == "scoring", t[:120])
    t = save(token_a, ta, {"q_rate": 1})
    _, t2 = vcall("DELETE", f"/gs/m/attachments/{aid2}", token_a)
    check("B9-15 提交后不能再改作答和附件", ub.body_code(t) != 200 and ub.body_code(t2) != 200, f"{t[:80]} / {t2[:80]}")
    _, t = vcall("GET", f"/gs/m/tasks/{ta['taskId']}/questionnaire", token_a)
    _, submitted = sheet(token_a, ta)
    check("B9-15b 已提交不能回看问卷或答卷", ub.body_code(t) == 403 and ub.body_code(submitted) == 403, t[:120])

    # 撤回后：原访问员不能再访问，新承接人另起一份、看不到旧答卷（收尾前做，收尾后不能发邀请）
    _, token_c, vc = verified_visitor(admin)
    _, token_d, vd = verified_visitor(admin)
    assign(tc, vc, token_c)
    answer_steps(token_c, tc, q_greet="o1", q_words=["b"])
    ub.call("POST", f"/gs/task/{tc['taskId']}/withdraw", admin, {"reason": "换人"}, headers=in_qa)
    _, t = vcall("GET", f"/gs/m/tasks/{tc['taskId']}/sheet", token_c)
    t2 = save(token_c, tc, {"q_rate": 1})
    check("B9-19 撤回后原访问员不能读写该任务", ub.body_code(t) != 200 and ub.body_code(t2) != 200, f"{t[:80]} / {t2[:80]}")
    assign(tc, vd, token_d)
    sh, t = sheet(token_d, tc)
    check("B9-19b 新承接人另起一份答卷，看不到旧作答", ub.body_code(t) == 200 and not sh.get("answers"), t[:160])

    # 收尾中：首次提交被拒，补正重提可以
    assign(tb, vb, token_b)
    answer_steps(token_b, tb, q_greet="o2", q_rate=3, q_photo=("b.png", PNG_HEAD + b"x" * 500, "image/png"))
    answer_steps(token_d, tc, q_greet="o2", q_rate=3)
    ub.call("PUT", f"/gs/round/{rid}/closing", admin, headers=in_qa)
    t = submit_finished(token_b, tb)
    check("B9-16 轮次收尾中不接受首次提交（必填已齐，被拒只因收尾）", ub.body_code(t) != 200 and "收尾" in t, t[:120])
    reason = "请核对问候情况并补传照片"
    _, returned = ub.call("POST", f"/gs/review/tasks/{ta['taskId']}/return", admin,
                          {"step": "ck", "target": "visitor", "reason": reason, "questionKeys": ["q_greet", "q_photo"]}, headers=in_qa)
    sh, _ = sheet(token_a, ta)
    t = save(token_a, ta, {"q_rate": 5})
    answer_steps(token_a, ta, q_greet="o1", q_words=["b"])
    photo_sheet, _ = sheet(token_a, ta)
    check("B9-17b 改为有问候后补答原先跳过的题，未退回的评分题保持锁定",
          (sh.get("answers", {}).get("q_greet") or {}).get("value") == "o2" and not sh.get("attachments")
          and (data(t) or {}).get("rejected") and not photo_sheet.get("answers"), t[:120])
    answer_steps(token_a, ta, q_photo=("new.png", PNG_HEAD + os.urandom(300), "image/png"))
    t2 = submit_finished(token_a, ta)
    check("B9-17 补正展示原因并保留原附件，收尾中可以重提", ub.body_code(returned) == 200 and sh.get("returnReason") == reason
          and any(str(f.get("attachmentId")) == str(aid2) for f in (photo_sheet.get("attachments") or {}).get("q_photo", []))
          and ub.body_code(t2) == 200
          and task_status(ta) == "rescoring", f"{str(sh)[:120]} / {t[:60]} / {t2[:60]}")

    status, t = vcall("GET", f"/gs/m/tasks/{tb['taskId']}/questionnaire", token_a)
    check("B9-18 不能拿别人任务的问卷", ub.body_code(t) != 200, t[:100])

    stale, _ = upload_attachment(token_d, tc["taskId"], "q_photo", "stale.png", PNG_HEAD + b"s" * 300, stop_after=0)
    _, t = ub.call("POST", "/gs/dispatch/jobs/run?uploadHours=0", admin, headers=in_qa)
    _, t2 = vcall("GET", f"/gs/m/attachments/{stale}", token_d)
    check("B9-21 定时任务清理长期未完成的上传", stale and (data(t) or {}).get("uploadsCleared", 0) >= 1
          and (data(t2) or {}).get("status") in (None, "cleared"), f"{t[:120]} / {t2[:120]}")

    status, t = ub.call("GET", f"/gs/m/tasks", admin)
    check("B9-20 后台用户不能调访问员端接口", denied(status, t), f"HTTP {status} {t[:80]}")


# ---------------------------------------------------------------- B10

def review_schema():
    """fill_schema 的变体：门头照片改为 AI 计分，隐藏题需要 CK 判定"""
    sc = fill_schema()
    sc[1]["children"][1]["gs"]["scoreSource"] = "ai"
    sc[1]["children"][2]["gs"]["required"] = True  # 选答不判分，审核用例需要一项必判的内部题。
    return sc


CONFIG_BASE = {"reminderHoursEnabled": True, "reminderHours": 72, "reminderDaysEnabled": True, "reminderDays": 7,
               "priceApprovalRatio": 30, "repeatLimitMonths": 6, "appealWindowDays": 7}
STEPS_TWO = [{"key": "ck", "name": "CK 评分", "passTo": "qc", "returnTo": ["visitor"]},
             {"key": "qc", "name": "QC 终审", "passTo": "release", "returnTo": ["visitor", "ck"]}]
STEPS_THREE = [{"key": "ck1", "name": "CK 初审", "passTo": "ck2", "returnTo": ["visitor"]},
               {"key": "ck2", "name": "CK 复审", "passTo": "qc", "returnTo": ["visitor", "ck1"]},
               {"key": "qc", "name": "QC 终审", "passTo": "release", "returnTo": ["visitor", "ck2"]}]


def b10():
    """评分与放行：AI 模拟成功与失败转 CK、缺判定拦截、按配置流转与退回、QC 抽样与批量放行、报告版本与结算条目。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    in_other = {"X-Tenant-Dynamic": ensure_tenant(admin, "qaiso2", "QA隔离测试租户二")}
    tag = str(random.randint(100000, 999999))

    def make_round(name, steps, rate, n):
        _, t = ub.call("PUT", "/gs/config", admin, {**CONFIG_BASE, "auditSteps": steps, "qcSampleRate": rate}, headers=in_qa)
        if ub.body_code(t) != 200:
            sys.exit(f"保存执行配置失败：{t[:200]}")
        ub.call("POST", "/gs/project", admin, {"projectName": f"QA审核{name}{tag}"}, headers=in_qa)
        _, t = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA审核{name}{tag}", admin, headers=in_qa)
        pid = rows(t)[0]["projectId"]
        _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": pid, "questionnaireName": f"QA审核问卷{name}{tag}",
                                                           "scoreMode": "pass_rate", "schema": review_schema()}, headers=in_qa)
        qid = data(t)
        ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin,
                {"answers": {"q_greet": "o1", "q_words": ["a"], "q_rate": 3, "q_photo": 8, "q_ck": {"judged": 5}}}, headers=in_qa)
        _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
        vid = (data(t) or {}).get("versionId")
        if not vid:
            sys.exit(f"审核问卷发布失败：{t[:300]}")
        codes = [f"V{tag}{name}{i}" for i in range(n)]
        for c in codes:
            ub.call("POST", "/gs/store", admin, {"storeCode": c, "storeName": f"审核门店{c}", "city": "武汉"}, headers=in_qa)
        _, t = ub.call("POST", "/gs/round", admin, {"projectId": pid, "roundName": f"QA审核轮{name}{tag}", "versionId": vid,
                                                   "startDate": "2026-12-15", "endDate": "2027-01-15", "admissionRequired": False}, headers=in_qa)
        rid = data(t)
        upload(f"/gs/round/{rid}/stores/import", admin, "l.xlsx", make_xlsx([["门店编码", "基准价"]] + [[c, "120"] for c in codes]),
               {"mode": "replace"}, in_qa)
        _, t = ub.call("POST", f"/gs/round/{rid}/publish", admin, headers=in_qa)
        if ub.body_code(t) != 200:
            sys.exit(f"发布轮次失败：{t[:200]}")
        _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
        return qid, rid, sorted(rows(t), key=lambda x: x["storeCode"])

    def assign(task, vid, token):
        ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": task["taskId"], "visitorIds": [vid]}, headers=in_qa)
        _, t = vcall("GET", "/gs/m/invitations", token)
        inv = [i for i in (data(t) or []) if str(i.get("taskId")) == str(task["taskId"]) and i["status"] == "sent"][0]
        vcall("POST", f"/gs/m/invitations/{inv['invitationId']}/accept", token)
        ub.call("POST", f"/gs/dispatch/invitations/{inv['invitationId']}/select", admin, headers=in_qa)

    def fill_submit(token, task):
        answer_steps(token, task, q_greet="o1", q_words=["a"], q_rate=4,
                     q_photo=("door.png", PNG_HEAD + os.urandom(400), "image/png"))
        return submit_finished(token, task)

    def detail(task):
        _, t = ub.call("GET", f"/gs/review/tasks/{task['taskId']}", admin, headers=in_qa)
        return data(t) or {}, t

    def q_of(d, key):
        return next((q for q in d.get("questions", []) if q.get("questionKey") == key), {})

    def wait_ai(task, want):
        for _ in range(40):
            d, _ = detail(task)
            st = (q_of(d, "q_photo").get("ai") or {}).get("status")
            if st == want:
                return d
            time.sleep(0.5)
        return detail(task)[0]

    def act(task, op, body):
        _, t = ub.call("POST", f"/gs/review/tasks/{task['taskId']}/{op}", admin, body, headers=in_qa)
        return t

    def judge(task, items):
        step = detail(task)[0].get("currentStep")
        _, t = ub.call("PUT", f"/gs/review/tasks/{task['taskId']}/judgements", admin, {"step": step, "items": items}, headers=in_qa)
        return t

    # ---- 第一轮：默认两步，QC 抽检 100%
    qid1, rid1, tasks1 = make_round("A", STEPS_TWO, 100, 3)
    mobile_a, token_a, va = verified_visitor(admin)
    _, token_b, vb = verified_visitor(admin)
    t1, t2 = tasks1[0], tasks1[1]
    ub.call("POST", "/gs/review/dev/ai-mode", admin, {"mode": "ok"}, headers=in_qa)
    assign(t1, va, token_a)
    t = fill_submit(token_a, t1)
    d = wait_ai(t1, "ok")
    check("B10-1 AI 模拟成功：门头照片得分为满分的 80%", ub.body_code(t) == 200 and str((q_of(d, "q_photo").get("ai") or {}).get("judged")) in ("8", "8.0", "8.00"),
          str(q_of(d, "q_photo"))[:200])
    hidden = q_of(d, "q_ck")
    check("B10-2 审核详情含对访问员隐藏的题，且需要判定", hidden.get("hiddenFromVisitor") is True and hidden.get("needsJudge") is True
          and "q_ck" in (d.get("missing") or []), str(hidden)[:160])
    t = act(t1, "pass", {"step": "ck"})
    check("B10-3 缺判定时不能通过", ub.body_code(t) != 200, t[:160])
    t = judge(t1, [{"questionKey": "q_ck", "judged": 12, "comment": "超出分值"}])
    check("B10-4 判定得分不能超过题目分值", ub.body_code(t) != 200, t[:120])
    done_before = int((find_visitor(admin, mobile_a) or {}).get("completedCount") or 0)
    judge(t1, [{"questionKey": "q_ck", "judged": 7, "comment": "基本符合"}])
    t = act(t1, "pass", {"step": "ck"})
    t_again = act(t1, "pass", {"step": "ck"})
    d, _ = detail(t1)
    check("B10-5 通过后进入 QC 步骤，抽检 100% 时被抽中；重复点击被拒", ub.body_code(t) == 200 and ub.body_code(t_again) != 200
          and d.get("currentStep") == "qc" and (d.get("task") or {}).get("qcSampled") is True, f"{t[:80]} / {t_again[:80]}")
    _, t = ub.call("PUT", f"/gs/review/tasks/{t1['taskId']}/judgements", admin,
                   {"step": "ck", "items": [{"questionKey": "q_ck", "judged": 1}]}, headers=in_qa)
    check("B10-5b 页面过期（步骤已变）时保存判定被拒", ub.body_code(t) != 200, t[:120])
    _, t = ub.call("POST", "/gs/review/release-batch", admin, {"roundId": rid1}, headers=in_qa)
    d, _ = detail(t1)
    # 本轮此时只有 t1 一个任务在 QC 步骤，且被抽中
    check("B10-6 批量放行跳过抽中的任务", ub.body_code(t) == 200 and (data(t) or {}).get("skippedSampled") == 1
          and (data(t) or {}).get("released") == 0
          and (d.get("task") or {}).get("status") == "qc", t[:160])
    t = act(t1, "release", {"step": "qc"})
    t_again = act(t1, "release", {"step": "qc"})
    _, rp = ub.call("GET", f"/gs/review/tasks/{t1['taskId']}/reports", admin, headers=in_qa)
    reports = data(rp) or []
    _, tr = ub.call("POST", f"/gs/questionnaire/{qid1}/trial", admin,
                    {"answers": {"q_greet": "o1", "q_words": ["a"], "q_rate": 4, "q_photo": {"judged": 8}, "q_ck": {"judged": 7}}}, headers=in_qa)
    # q_greet 10、q_words 6、q_rate 8、q_photo 8，隐藏核对项 7 分不计入。
    expect_total = 80
    check("B10-7 放行生成报告版本 1，总分与引擎试填一致；重复放行不重复生成",
          ub.body_code(t) == 200 and ub.body_code(t_again) != 200 and len(reports) == 1 and reports[0].get("versionNo") == 1
          and (data(tr) or {}).get("total") == expect_total
          and float(reports[0].get("total")) == expect_total, f"{t[:80]} / {reports} / 试填 {tr[:200]} / 期望 {expect_total}")
    out = dev_sql(f"select amount, status from gs_settlement_item where task_id = {t1['taskId']}")
    check("B10-8 放行生成结算条目，金额等于最终单价", "120" in out and "pending" in out, out[-200:])
    v = find_visitor(admin, mobile_a)
    check("B10-9 放行后访问员完成数加 1", int(v.get("completedCount") or 0) == done_before + 1, f"{done_before} -> {v.get('completedCount')}")

    # 第二个任务：AI 失败转 CK、CK 改答案改变跳转、退回访问员后补正
    ub.call("POST", "/gs/review/dev/ai-mode", admin, {"mode": "fail"}, headers=in_qa)
    assign(t2, vb, token_b)
    fill_submit(token_b, t2)
    d = wait_ai(t2, "failed")
    check("B10-10 AI 失败时该题转给 CK", "q_photo" in (d.get("missing") or []), str(q_of(d, "q_photo"))[:160])
    judge(t2, [{"questionKey": "q_greet", "value": "o2", "comment": "录音显示未问候"}])
    d, _ = detail(t2)
    check("B10-11 CK 改单选答案后跳转随之变化", q_of(d, "q_words").get("skipped") is True
          and (q_of(d, "q_greet").get("final") or {}).get("layer") == "ck", str(q_of(d, "q_words"))[:120])
    t = act(t2, "return", {"step": "ck", "target": "qc", "reason": "不允许的去向"})
    check("B10-12 退回去向必须在配置里", ub.body_code(t) != 200, t[:120])
    reason = "请核对问候情况并补传照片"
    empty = act(t2, "return", {"step": "ck", "target": "visitor", "reason": reason})
    hidden = act(t2, "return", {"step": "ck", "target": "visitor", "reason": reason, "questionKeys": ["q_ck"]})
    check("B10-12b 退回访问员不能漏选补正题或选择内部题",
          ub.body_code(empty) != 200 and ub.body_code(hidden) != 200, f"{empty[:80]} / {hidden[:80]}")
    t = act(t2, "return", {"step": "ck", "target": "visitor", "reason": reason, "questionKeys": ["q_photo", "q_greet"]})
    _, tk = ub.call("GET", f"/gs/task/{t2['taskId']}", admin, headers=in_qa)
    _, sh = vcall("GET", f"/gs/m/tasks/{t2['taskId']}/sheet", token_b)
    check("B10-13 退回按问卷顺序只开放首道指定题，保留原答并展示原因",
          ub.body_code(t) == 200 and (data(tk) or {}).get("status") == "returned"
          and (data(sh) or {}).get("returnReason") == reason and not (data(sh) or {}).get("attachments")
          and list((data(sh) or {}).get("answers") or {}) == ["q_greet"]
          and data(sh)["answers"]["q_greet"]["value"] == "o1", f"{t[:80]} / {sh[:120]}")
    ub.call("POST", "/gs/review/dev/ai-mode", admin, {"mode": "ok"}, headers=in_qa)
    answer_steps(token_b, t2, q_greet="o2", q_photo=("clear.png", PNG_HEAD + os.urandom(400), "image/png"))
    t = submit_finished(token_b, t2)
    d = wait_ai(t2, "ok")
    check("B10-14 补正重提后回到第一步、重新 AI 判定，CK 判过的题标出访问员已修改", ub.body_code(t) == 200 and d.get("currentStep") == "ck"
          and (q_of(d, "q_photo").get("ai") or {}).get("status") == "ok" and q_of(d, "q_greet").get("changedByVisitor") is True
          and (q_of(d, "q_greet").get("final") or {}).get("layer") == "visitor" and q_of(d, "q_words").get("skipped") is True
          and str((q_of(d, "q_rate").get("visitor") or {}).get("value")) == "4",
          f"{t[:80]} / {str(q_of(d, 'q_greet'))[:160]}")

    # ---- 第二轮：自定义三步，QC 抽检 0%
    qid2, rid2, tasks2 = make_round("B", STEPS_THREE, 0, 2)
    _, token_c, vc = verified_visitor(admin)
    t3 = tasks2[0]
    assign(t3, vc, token_c)
    fill_submit(token_c, t3)
    wait_ai(t3, "ok")
    judge(t3, [{"questionKey": "q_ck", "judged": 9}])
    t = act(t3, "pass", {"step": "ck1"})
    d, _ = detail(t3)
    step_after_1 = d.get("currentStep")
    t2r = act(t3, "return", {"step": "ck2", "target": "ck1", "reason": "复审发现问题"})
    d, _ = detail(t3)
    check("B10-15 自定义三步按配置流转，并能退回上一步", ub.body_code(t) == 200 and step_after_1 == "ck2"
          and ub.body_code(t2r) == 200 and d.get("currentStep") == "ck1" and (d.get("task") or {}).get("status") == "scoring",
          f"{step_after_1} / {t2r[:80]}")
    act(t3, "pass", {"step": "ck1"})
    act(t3, "pass", {"step": "ck2"})
    d, _ = detail(t3)
    _, t = ub.call("POST", "/gs/review/release-batch", admin, {"roundId": rid2}, headers=in_qa)
    _, tk = ub.call("GET", f"/gs/task/{t3['taskId']}", admin, headers=in_qa)
    check("B10-16 抽检 0% 时未被抽中，批量放行可以放行", (d.get("task") or {}).get("qcSampled") is False
          and (data(t) or {}).get("released", 0) >= 1 and (data(tk) or {}).get("status") == "released", f"{t[:120]}")

    _, t = ub.call("GET", f"/gs/review/tasks/{t2['taskId']}", admin, headers=in_other)
    check("B10-17 其他租户看不到审核详情", ub.body_code(t) != 200 or not data(t), t[:120])
    status, t = vcall("GET", "/gs/review/tasks?pageNum=1&pageSize=10", token_a)
    check("B10-18 访问员不能调审核接口", denied(status, t), f"HTTP {status} {t[:80]}")
    _, t = ub.call("GET", f"/gs/review/tasks?pageNum=1&pageSize=50&roundId={rid1}&status=rescoring", admin, headers=in_qa)
    row = [r for r in rows(t) if str(r["taskId"]) == str(t2["taskId"])]
    check("B10-19 审核列表带当前步骤与提交次数", row and row[0].get("currentStepName") == "CK 评分" and int(row[0].get("submitCount") or 0) == 2,
          str(row)[:200])

    # 并发放行：同一任务两个请求同时放行，只生成一份报告与一条结算条目
    import threading
    judge(t2, [{"questionKey": "q_ck", "judged": 6}])
    act(t2, "pass", {"step": "ck"})
    res = {}
    ths = [threading.Thread(target=lambda k=k: res.__setitem__(k, act(t2, "release", {"step": "qc"}))) for k in ("x", "y")]
    for th in ths:
        th.start()
    for th in ths:
        th.join()
    _, rp = ub.call("GET", f"/gs/review/tasks/{t2['taskId']}/reports", admin, headers=in_qa)
    out = dev_sql(f"select count(*) as n from gs_settlement_item where task_id = {t2['taskId']}")
    oks = sum(1 for v in res.values() if ub.body_code(v) == 200)
    check("B10-20 并发放行只成功一次，只有一份报告与一条结算条目", oks == 1 and len(data(rp) or []) == 1 and out.strip() == "1",
          f"{[v[:60] for v in res.values()]} / {out[-80:]}")


# ---------------------------------------------------------------- B11

def wav_bytes(n=2000):
    return b"RIFF" + (n + 36).to_bytes(4, "little") + b"WAVEfmt " + os.urandom(n)


def vupload(path, token, fields, filename, content, ctype):
    """访问员 multipart 上传，返回 (状态码, 响应文本)"""
    boundary = uuid.uuid4().hex
    parts = [f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode() for k, v in fields.items()]
    parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
                 f'Content-Type: {ctype}\r\n\r\n'.encode() + content + b"\r\n")
    parts.append(f"--{boundary}--\r\n".encode())
    h = {"Content-Type": f"multipart/form-data; boundary={boundary}", "clientid": VISITOR_CLIENT, "Authorization": "Bearer " + token}
    req = urllib.request.Request(ub.BASE + path, data=b"".join(parts), method="POST", headers=h)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode(errors="replace")


def dictation_schema():
    """review_schema 加两道文本题：q_story 开了转写，q_note 没开"""
    sc = review_schema()
    sc[0]["children"].append({"type": "input", "field": "q_story", "title": "描述迎宾过程", "props": {"type": "textarea"},
                              "gs": {"kind": "textarea", "score": 5, "weight": 1, "required": True, "scoreSource": "ck", "transcribe": True}})
    sc[0]["children"].append({"type": "input", "field": "q_note", "title": "其他备注",
                              "gs": {"kind": "text", "score": 0, "weight": 1, "required": False, "scoreSource": "ck"}})
    return sc


def b11():
    """口述转写：录音上传、模拟转写与整理、资格与格式拦截、越权、提交后不可口述、服务失败时手工填写。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    tag = str(random.randint(100000, 999999))
    ub.call("PUT", "/gs/config", admin, {**CONFIG_BASE, "auditSteps": STEPS_TWO, "qcSampleRate": 20}, headers=in_qa)
    ub.call("POST", "/gs/project", admin, {"projectName": f"QA口述{tag}"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA口述{tag}", admin, headers=in_qa)
    pid = rows(t)[0]["projectId"]
    _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": pid, "questionnaireName": f"QA口述问卷{tag}",
                                                       "scoreMode": "pass_rate", "schema": dictation_schema()}, headers=in_qa)
    qid = data(t)
    ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin,
            {"answers": {"q_greet": "o1", "q_words": ["a"], "q_rate": 3, "q_photo": 8, "q_ck": {"judged": 5},
                         "q_story": {"judged": 4}}}, headers=in_qa)
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    vid = (data(t) or {}).get("versionId")
    if not vid:
        sys.exit(f"口述问卷发布失败：{t[:300]}")
    codes = [f"K{tag}{i}" for i in range(2)]
    for c in codes:
        ub.call("POST", "/gs/store", admin, {"storeCode": c, "storeName": f"口述门店{c}", "city": "成都"}, headers=in_qa)
    _, t = ub.call("POST", "/gs/round", admin, {"projectId": pid, "roundName": f"QA口述轮{tag}", "versionId": vid,
                                               "startDate": "2026-12-15", "endDate": "2027-01-15", "admissionRequired": False}, headers=in_qa)
    rid = data(t)
    upload(f"/gs/round/{rid}/stores/import", admin, "l.xlsx", make_xlsx([["门店编码", "基准价"]] + [[c, "90"] for c in codes]),
           {"mode": "replace"}, in_qa)
    ub.call("POST", f"/gs/round/{rid}/publish", admin, headers=in_qa)
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    ta, tb = sorted(rows(t), key=lambda x: x["storeCode"])

    def assign(task, vid_, token):
        ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": task["taskId"], "visitorIds": [vid_]}, headers=in_qa)
        _, t = vcall("GET", "/gs/m/invitations", token)
        inv = [i for i in (data(t) or []) if str(i.get("taskId")) == str(task["taskId"]) and i["status"] == "sent"][0]
        vcall("POST", f"/gs/m/invitations/{inv['invitationId']}/accept", token)
        ub.call("POST", f"/gs/dispatch/invitations/{inv['invitationId']}/select", admin, headers=in_qa)

    def dictate(token, task, key, name="a.wav", content=None, ctype="audio/wav", dur=12):
        # 上传按访问员每分钟限 5 次（线上规则）；被限流时等待重试，保证断言看到的是业务规则的结果
        for _ in range(10):
            t = vupload("/gs/m/dictations", token, {"taskId": task["taskId"], "questionKey": key, "durationSec": dur},
                        name, content if content is not None else wav_bytes(), ctype)[1]
            if "频繁" not in t:
                return t
            time.sleep(8)
        return t

    def wait_done(token, did):
        for _ in range(40):
            _, t = vcall("GET", f"/gs/m/dictations/{did}", token)
            d = data(t) or {}
            if d.get("status") in ("done", "failed"):
                return d
            time.sleep(0.5)
        return d

    _, token_a, va = verified_visitor(admin)
    _, token_b, vb = verified_visitor(admin)
    assign(ta, va, token_a)
    assign(tb, vb, token_b)
    ub.call("POST", "/gs/review/dev/speech-mode", admin, {"mode": "ok"}, headers=in_qa)

    answer_steps(token_a, ta, q_greet="o1", q_words=["a"])
    _, t = vcall("GET", f"/gs/m/tasks/{ta['taskId']}/questionnaire", token_a)
    story = [q for q in (data(t) or {}).get("questions", []) if q.get("questionKey") == "q_story"]
    check("B11-1 下发的问卷标出开了转写的题", story and story[0].get("transcribe") is True, str(story)[:160])
    t = dictate(token_a, ta, "q_story")
    did = (data(t) or {}).get("dictationId")
    d = wait_done(token_a, did) if did else {}
    check("B11-2 上传录音后模拟转写完成，原文与整理结果非空", d.get("status") == "done" and d.get("transcript") and d.get("organized"),
          f"{t[:120]} / {str(d)[:160]}")
    _, t = vcall("POST", f"/gs/m/dictations/{did}/organize", token_a, {"transcript": "嗯，店员主动问好，然后那个介绍了新品"})
    org = (data(t) or {}).get("organized") or ""
    check("B11-3 改原文后重新整理", ub.body_code(t) == 200 and "店员主动问好" in org, t[:160])
    _, t = vcall("GET", f"/gs/m/dictations?taskId={ta['taskId']}&questionKey=q_story", token_a)
    check("B11-4 能查看本题的口述记录", len(data(t) or []) >= 1, t[:120])

    t1 = dictate(token_a, ta, "q_story", name="a.exe", content=b"MZ" + os.urandom(100), ctype="application/octet-stream")
    t2 = dictate(token_a, ta, "q_story", name="fake.wav", content=b"not audio" * 20)
    t3 = dictate(token_a, ta, "q_story", dur=601)
    check("B11-6 格式、文件头、时长不符的录音被拒", all(ub.body_code(x) != 200 for x in (t1, t2, t3))
          and any(w in t1 for w in ("格式", "扩展名", "类型")) and any(w in t2 for w in ("格式", "内容", "文件头"))
          and "时长" in t3, f"{t1[:60]} / {t2[:60]} / {t3[:60]}")

    _, t = vcall("GET", f"/gs/m/dictations/{did}", token_b)
    _, t2 = vcall("GET", f"/gs/m/dictations?taskId={ta['taskId']}&questionKey=q_story", token_b)
    t3 = dictate(token_b, ta, "q_story")
    _, t4 = vcall("POST", f"/gs/m/dictations/{did}/organize", token_b, {"transcript": "越权整理"})
    check("B11-7 其他访问员读不到、不能整理、也不能往别人的任务口述", ub.body_code(t) != 200 and ub.body_code(t4) != 200
          and (ub.body_code(t2) != 200 or data(t2) == [])
          and ub.body_code(t3) != 200, f"{t[:60]} / {t2[:60]} / {t3[:60]}")

    answer_steps(token_a, ta, q_story=org)
    _, old = vcall("GET", f"/gs/m/dictations/{did}", token_a)
    _, old_list = vcall("GET", f"/gs/m/dictations?taskId={ta['taskId']}&questionKey=q_story", token_a)
    check("B11-4b 锁题后旧口述详情和列表均不可读",
          all(ub.body_code(x) not in (None, 200) and not data(x) for x in (old, old_list)), old[:80])
    # 在相应题目成为当前题时检查口述资格，避免被题序校验提前挡住。
    note = dictate(token_a, ta, "q_note")
    answer_steps(token_a, ta, q_note=None, q_rate=4)
    photo = dictate(token_a, ta, "q_photo")
    hidden = dictate(token_a, ta, "q_ck")
    check("B11-5 没开转写的题、附件题、对访问员隐藏的题不能口述",
          all(ub.body_code(x) not in (None, 200, 401) and "频繁" not in x for x in (note, photo, hidden))
          and "未开启" in note and "文本题" in photo and "当前题" in hidden, f"{note[:80]} / {photo[:80]} / {hidden[:80]}")
    answer_steps(token_a, ta, q_photo=("door.png", PNG_HEAD + os.urandom(300), "image/png"))
    t = submit_finished(token_a, ta)
    t2 = dictate(token_a, ta, "q_story")
    _, t3 = vcall("POST", f"/gs/m/dictations/{did}/organize", token_a, {})
    check("B11-8 整理结果填入答案后可以提交；提交后不能再口述、不能重新整理", ub.body_code(t) == 200 and ub.body_code(t2) != 200
          and ub.body_code(t3) != 200 and "频繁" not in t2 + t3, f"{t[:80]} / {t2[:80]} / {t3[:80]}")
    _, t = ub.call("GET", f"/gs/review/tasks/{ta['taskId']}", admin, headers=in_qa)
    q = next((x for x in (data(t) or {}).get("questions", []) if x.get("questionKey") == "q_story"), {})
    check("B11-9 审核详情能看到口述记录", len(q.get("dictations") or []) >= 1 and (q.get("visitor") or {}).get("value") == org,
          str(q)[:200])

    ub.call("POST", "/gs/review/dev/speech-mode", admin, {"mode": "fail"}, headers=in_qa)
    answer_steps(token_b, tb, q_greet="o1", q_words=["a"])
    t = dictate(token_b, tb, "q_story")
    d = wait_done(token_b, (data(t) or {}).get("dictationId")) if (data(t) or {}).get("dictationId") else {}
    ub.call("POST", "/gs/review/dev/speech-mode", admin, {"mode": "ok"}, headers=in_qa)
    answer_steps(token_b, tb, q_story="手工填写的迎宾过程", q_note=None, q_rate=3,
                 q_photo=("door.png", PNG_HEAD + os.urandom(300), "image/png"))
    t2 = submit_finished(token_b, tb)
    check("B11-10 服务失败时记录为失败并带提示，访问员仍可手工填写并提交", d.get("status") == "failed" and d.get("error")
          and ub.body_code(t2) == 200, f"{str(d)[:120]} / {t2[:80]}")


# ---------------------------------------------------------------- B12

STEPS_ONE = [{"key": "ck", "name": "CK 评分", "passTo": "release", "returnTo": ["visitor"]}]


def upload_as(path, token, fields, filename, content, ctype, headers):
    """后台用户 multipart 上传（可指定文件类型），返回 (状态码, 响应文本)"""
    boundary = uuid.uuid4().hex
    parts = [f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode() for k, v in fields.items()]
    parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
                 f'Content-Type: {ctype}\r\n\r\n'.encode() + content + b"\r\n")
    parts.append(f"--{boundary}--\r\n".encode())
    h = {"Content-Type": f"multipart/form-data; boundary={boundary}", "clientid": ub.CLIENT_ID, "Authorization": "Bearer " + token}
    h.update(headers)
    req = urllib.request.Request(ub.BASE + path, data=b"".join(parts), method="POST", headers=h)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, r.read().decode(errors="replace")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode(errors="replace")


def download(path, token, headers):
    h = {"clientid": ub.CLIENT_ID, "Authorization": "Bearer " + token, "Content-Type": "application/json"}
    h.update(headers)
    req = urllib.request.Request(ub.BASE + path, data=b"{}", method="POST", headers=h)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, r.read()
    except urllib.error.HTTPError as e:
        return e.code, e.read()


def xlsx_rows(content):
    """读取 xlsx 第一个工作表的行数"""
    with zipfile.ZipFile(io.BytesIO(content)) as z:
        name = sorted(n for n in z.namelist() if n.startswith("xl/worksheets/sheet"))[0]
        return z.read(name).decode().count("<row ")


def report_schema():
    """review_schema 的变体：q_words 对客户隐藏，加一道录音附件题"""
    sc = review_schema()
    sc[0]["children"][1]["gs"]["hiddenFromClient"] = True
    sc[1]["children"].append({"type": "gsAttachment", "field": "q_audio", "title": "现场录音",
                              "gs": {"kind": "audio", "score": 0, "weight": 1, "required": False, "scoreSource": "ck",
                                     "attachmentFormats": ["mp3"]}})
    return sc


def b12():
    """报告与客户端：已放行报告、客户门店范围、隐藏题、附件与录音权限、汇总指标、导出、上传报告。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    tag = str(random.randint(100000, 999999))
    ub.call("PUT", "/gs/config", admin, {**CONFIG_BASE, "auditSteps": STEPS_ONE, "qcSampleRate": 0, "passLine": 60}, headers=in_qa)
    ub.call("POST", "/gs/project", admin, {"projectName": f"QA报告{tag}"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA报告{tag}", admin, headers=in_qa)
    pid = rows(t)[0]["projectId"]
    _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": pid, "questionnaireName": f"QA报告问卷{tag}",
                                                       "scoreMode": "pass_rate", "schema": report_schema()}, headers=in_qa)
    qid = data(t)
    ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin,
            {"answers": {"q_greet": "o1", "q_words": ["a"], "q_rate": 3, "q_photo": 8, "q_ck": {"judged": 5}}}, headers=in_qa)
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    vid = (data(t) or {}).get("versionId")
    if not vid:
        sys.exit(f"报告问卷发布失败：{t[:300]}")
    specs = [("0", "华东", "杭州一区"), ("1", "华东", "杭州一区"), ("2", "华北", "北京一区"), ("3", "华北", "北京一区")]
    for i, region, sub in specs:
        ub.call("POST", "/gs/store", admin, {"storeCode": f"P{tag}{i}", "storeName": f"报告门店{i}", "city": "杭州" if region == "华东" else "北京",
                                             "region": region, "subRegion": sub}, headers=in_qa)
    _, t = ub.call("POST", "/gs/round", admin, {"projectId": pid, "roundName": f"QA报告轮{tag}", "versionId": vid,
                                               "startDate": "2026-12-15", "endDate": "2027-01-15", "admissionRequired": False}, headers=in_qa)
    rid = data(t)
    upload(f"/gs/round/{rid}/stores/import", admin, "l.xlsx",
           make_xlsx([["门店编码", "基准价"]] + [[f"P{tag}{i}", "100"] for i, _, _ in specs]), {"mode": "replace"}, in_qa)
    ub.call("POST", f"/gs/round/{rid}/publish", admin, headers=in_qa)
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    t0, t1, t2, t3 = sorted(rows(t), key=lambda x: x["storeCode"])
    ub.call("POST", f"/gs/task/{t3['taskId']}/cancel", admin, {"reason": "门店关闭"}, headers=in_qa)
    ub.call("POST", "/gs/review/dev/ai-mode", admin, {"mode": "ok"}, headers=in_qa)

    def release(task, rate):
        _, token, vid_ = verified_visitor(admin)
        ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": task["taskId"], "visitorIds": [vid_]}, headers=in_qa)
        _, t = vcall("GET", "/gs/m/invitations", token)
        inv = [i for i in (data(t) or []) if str(i.get("taskId")) == str(task["taskId"]) and i["status"] == "sent"][0]
        vcall("POST", f"/gs/m/invitations/{inv['invitationId']}/accept", token)
        ub.call("POST", f"/gs/dispatch/invitations/{inv['invitationId']}/select", admin, headers=in_qa)
        answer_steps(token, task, q_greet="o1", q_words=["a"], q_rate=rate,
                     q_photo=("door.png", PNG_HEAD + os.urandom(300), "image/png"),
                     q_audio=("voice.mp3", b"ID3" + os.urandom(500), "audio/mpeg"))
        t = submit_finished(token, task)
        if ub.body_code(t) != 200:
            sys.exit(f"提交失败：{t[:200]}")
        for _ in range(40):
            _, t = ub.call("GET", f"/gs/review/tasks/{task['taskId']}", admin, headers=in_qa)
            q = next((x for x in (data(t) or {}).get("questions", []) if x.get("questionKey") == "q_photo"), {})
            if (q.get("ai") or {}).get("status") == "ok":
                break
            time.sleep(0.5)
        ub.call("PUT", f"/gs/review/tasks/{task['taskId']}/judgements", admin,
                {"step": "ck", "items": [{"questionKey": "q_ck", "judged": 6}]}, headers=in_qa)
        _, t = ub.call("POST", f"/gs/review/tasks/{task['taskId']}/pass", admin, {"step": "ck"}, headers=in_qa)
        if ub.body_code(t) != 200:
            sys.exit(f"放行失败：{t[:200]}")
        _, t = ub.call("GET", f"/gs/review/tasks/{task['taskId']}/reports", admin, headers=in_qa)
        return float((data(t) or [{}])[0].get("total"))

    total0 = release(t0, 5)
    total2 = release(t2, 1)

    _, t = ub.call("GET", f"/gs/report/tasks?roundId={rid}&pageNum=1&pageSize=50", admin, headers=in_qa)
    listed = {r["storeCode"]: r for r in rows(t)}
    check("B12-1 员工看到轮次的全部已放行任务", set(listed) == {t0["storeCode"], t2["storeCode"]}, str(list(listed))[:120])
    _, t = ub.call("GET", f"/gs/report/tasks/{t0['taskId']}", admin, headers=in_qa)
    rep = data(t) or {}
    keys = {q.get("questionKey"): q for m in rep.get("modules", []) for q in m.get("questions", [])}
    check("B12-2 单店报告总分与审核报告版本一致，员工能看到对客户隐藏的题", float(rep.get("total") or -1) == total0
          and keys.get("q_words", {}).get("hiddenFromClient") is True and rep.get("versions"), f"{rep.get('total')} vs {total0}")
    greet = keys.get("q_greet", {})
    check("B12-3 答案显示为选项文字", greet.get("answerText") == "是", str(greet)[:120])

    cust_name = f"qarep{tag}"
    ub.call("POST", "/gs/customer", admin, {"userName": cust_name, "nickName": "QA报告客户", "password": QA_PASSWORD,
                                           "phonenumber": "136" + tag + "00", "email": f"qa-rep{tag}@example.com",
                                           "accountKind": "sub", "audioAllowed": "0", "attachmentAllowed": "1", "appealAllowed": "1"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/customer/list?pageNum=1&pageSize=50&userName={cust_name}", admin, headers=in_qa)
    cust_id = [r for r in rows(t) if r.get("userName") == cust_name][0]["userId"]
    _, t = ub.call("GET", f"/gs/store/list?pageNum=1&pageSize=50&storeCode=P{tag}0", admin, headers=in_qa)
    s0 = [r for r in rows(t) if r["storeCode"] == f"P{tag}0"][0]
    ub.call("PUT", "/gs/customer/stores", admin, {"userIds": [cust_id], "storeIds": [s0["storeId"]], "mode": "replace"}, headers=in_qa)
    customer = ub.login(cust_name, QA_PASSWORD, tenant_code=ub.QA_TENANT_CODE)
    ch = {"X-Tenant-Code": ub.QA_TENANT_CODE}

    _, t = ub.call("GET", f"/gs/report/tasks?roundId={rid}&pageNum=1&pageSize=50", customer, headers=ch)
    _, t2r = ub.call("GET", f"/gs/report/tasks/{t2['taskId']}", customer, headers=ch)
    check("B12-4 客户只看到授权门店的已放行报告，未授权门店的详情被拒", [r["storeCode"] for r in rows(t)] == [t0["storeCode"]]
          and ub.body_code(t2r) != 200 and "报告不存在" in t2r, f"{t[:120]} / {t2r[:80]}")
    _, t = ub.call("GET", f"/gs/report/tasks/{t0['taskId']}", customer, headers=ch)
    crep = data(t) or {}
    ckeys = {q.get("questionKey"): q for m in crep.get("modules", []) for q in m.get("questions", [])}
    check("B12-5 对客户隐藏的题客户看不到，总分不变", "q_words" not in ckeys and "q_greet" in ckeys and float(crep.get("total") or -1) == total0,
          str(list(ckeys))[:160])
    photo = (ckeys.get("q_photo", {}).get("attachments") or [{}])[0]
    audio = (ckeys.get("q_audio", {}).get("attachments") or [{}])[0]
    _, tp = ub.call("GET", f"/gs/report/attachments/{photo.get('attachmentId')}/url", customer, headers=ch)
    _, ta = ub.call("GET", f"/gs/report/attachments/{audio.get('attachmentId')}/url", customer, headers=ch)
    check("B12-6 有附件权限能取图片地址，没有录音权限取不到录音地址", ub.body_code(tp) == 200 and (data(tp) or {}).get("url")
          and ub.body_code(ta) != 200 and "录音" in ta and "url" not in str(data(ta) or ""), f"{tp[:100]} / {ta[:100]}")
    _, t = ub.call("GET", f"/gs/report/attachments/{photo.get('attachmentId')}/url", admin, headers=in_qa)
    _, ta2 = ub.call("GET", f"/gs/report/attachments/{audio.get('attachmentId')}/url", admin, headers=in_qa)
    check("B12-6b 员工不受附件与录音开关限制", ub.body_code(t) == 200 and ub.body_code(ta2) == 200, f"{t[:80]} / {ta2[:80]}")
    _, t = ub.call("GET", f"/gs/customer/{cust_id}", admin, headers=in_qa)
    prof = data(t) or {}
    ub.call("PUT", "/gs/customer", admin, {**{k: prof.get(k) for k in ("userId", "nickName", "phonenumber", "email", "accountKind", "attachmentAllowed", "appealAllowed")},
                                          "audioAllowed": "1"}, headers=in_qa)
    _, ta3 = ub.call("GET", f"/gs/report/attachments/{audio.get('attachmentId')}/url", customer, headers=ch)
    check("B12-6c 打开录音开关后客户能取到录音地址", ub.body_code(ta3) == 200 and (data(ta3) or {}).get("url"), ta3[:100])
    _, t = ub.call("GET", f"/gs/customer/{cust_id}", admin, headers=in_qa)
    prof = data(t) or {}
    ub.call("PUT", "/gs/customer", admin, {**{k: prof.get(k) for k in ("userId", "nickName", "phonenumber", "email", "accountKind", "audioAllowed", "appealAllowed")},
                                          "attachmentAllowed": "0"}, headers=in_qa)
    _, tp = ub.call("GET", f"/gs/report/attachments/{photo.get('attachmentId')}/url", customer, headers=ch)
    check("B12-7 关掉附件开关后图片地址也取不到", ub.body_code(tp) != 200 and "附件" in tp, tp[:120])

    _, t = ub.call("GET", f"/gs/report/summary?roundId={rid}&dimension=national", admin, headers=in_qa)
    nat = ((data(t) or {}).get("rows") or [{}])[0]
    exp_avg = round((total0 + total2) / 2, 2)
    exp_pass = sum(1 for x in (total0, total2) if x >= 60)
    check("B12-8 全国汇总：未取消任务 3、放行 2、完成率 66.67、平均分与合格数与手算一致",
          nat.get("taskCount") == 3 and nat.get("releasedCount") == 2 and float(nat.get("completionRate") or 0) == 66.67
          and float(nat.get("avgTotal") or -1) == exp_avg and nat.get("passCount") == exp_pass
          and float((data(t) or {}).get("passLine") or 0) == 60, f"{nat} 期望均分 {exp_avg} 合格 {exp_pass}")
    _, t = ub.call("GET", f"/gs/report/summary?roundId={rid}&dimension=region", admin, headers=in_qa)
    reg = {r.get("label"): r for r in (data(t) or {}).get("rows", [])}
    check("B12-9 大区汇总：华东 2 店放行 1，华北 1 店（另 1 店已取消）放行 1",
          reg.get("华东", {}).get("taskCount") == 2 and reg.get("华东", {}).get("releasedCount") == 1
          and reg.get("华北", {}).get("taskCount") == 1 and float(reg.get("华北", {}).get("avgTotal") or -1) == total2, str(reg)[:240])
    _, t = ub.call("GET", f"/gs/report/summary?roundId={rid}&dimension=national", customer, headers=ch)
    cnat = ((data(t) or {}).get("rows") or [{}])[0]
    check("B12-10 客户的汇总只统计授权门店", cnat.get("taskCount") == 1 and cnat.get("releasedCount") == 1, str(cnat)[:160])

    st, xl = download(f"/gs/report/export-tasks?roundId={rid}", admin, in_qa)
    st2, xl2 = download(f"/gs/report/export?roundId={rid}&dimension=region", admin, in_qa)
    ok = st == 200 and xl[:2] == b"PK" and st2 == 200 and xl2[:2] == b"PK"
    n1 = xlsx_rows(xl) if ok else -1
    n2 = xlsx_rows(xl2) if ok else -1
    check("B12-11 导出明细与汇总，行数与页面一致（含表头一行）", ok and n1 == len(listed) + 1 and n2 == len(reg) + 1, f"{st} {n1} / {st2} {n2}")

    pdf = b"%PDF-1.4\n" + os.urandom(200)
    _, t = upload_as("/gs/report/files", admin, {"taskId": t1["taskId"], "title": "定制报告"}, "r.pdf", pdf, "application/pdf", in_qa)
    fid_unrel = data(t) if not isinstance(data(t), dict) else (data(t) or {}).get("fileId")
    _, t = ub.call("POST", f"/gs/report/files/{fid_unrel}/publish", admin, headers=in_qa)
    check("B12-12 任务未放行时可以上传草稿，但不能发布", bool(fid_unrel) and ub.body_code(t) != 200 and "放行" in t, t[:120])
    _, t = upload_as("/gs/report/files", admin, {"taskId": t0["taskId"], "title": "定制报告"}, "v1.pdf", pdf, "application/pdf", in_qa)
    fid = data(t) if not isinstance(data(t), dict) else (data(t) or {}).get("fileId")
    upload_as("/gs/report/files", admin, {"taskId": t0["taskId"], "title": "定制报告", "fileId": fid}, "v2.pdf", pdf, "application/pdf", in_qa)
    _, t = ub.call("POST", f"/gs/report/files/{fid}/publish", admin, headers=in_qa)
    _, tc = ub.call("GET", f"/gs/report/tasks/{t0['taskId']}", customer, headers=ch)
    files = (data(tc) or {}).get("files") or []
    check("B12-13 传第 2 版后发布，客户看到最新版本", ub.body_code(t) == 200 and files and files[0].get("versionNo") == 2, f"{t[:80]} / {files}")
    _, tu_old = ub.call("GET", f"/gs/report/files/{fid}/url?versionNo=1", customer, headers=ch)
    check("B12-13b 客户只能取上传报告的当前版本", ub.body_code(tu_old) != 200, tu_old[:100])
    ub.call("POST", f"/gs/report/files/{fid}/withdraw", admin, headers=in_qa)
    _, tc = ub.call("GET", f"/gs/report/tasks/{t0['taskId']}", customer, headers=ch)
    _, tu = ub.call("GET", f"/gs/report/files/{fid}/url", customer, headers=ch)
    check("B12-14 撤下后客户看不到，也取不到文件地址", not (data(tc) or {}).get("files") and ub.body_code(tu) != 200, f"{tc[:80]} / {tu[:80]}")
    _, t = upload_as("/gs/report/files", customer, {"taskId": t0["taskId"], "title": "客户上传"}, "c.pdf", pdf, "application/pdf", ch)
    check("B12-15 客户不能上传报告", ub.body_code(t) != 200, t[:100])
    _, t = upload_as("/gs/report/files", admin, {"taskId": t0["taskId"], "title": "伪装"}, "x.pdf", b"MZ" + os.urandom(100), "application/pdf", in_qa)
    check("B12-16 文件头与扩展名不符的报告被拒", ub.body_code(t) != 200, t[:100])

    _, vtoken, _ = verified_visitor(admin)
    status, t = vcall("GET", f"/gs/report/tasks?roundId={rid}&pageNum=1&pageSize=10", vtoken)
    check("B12-17 访问员不能调报告接口", denied(status, t), f"HTTP {status} {t[:80]}")


# ---------------------------------------------------------------- 公共：建轮次并把任务走到放行（B13 起使用）

def setup_release_round(admin, in_qa, tag, name, store_specs, price="100", steps=None, extra_config=None):
    """单步审核配置（CK 一步即放行）下建项目、问卷（report_schema）、门店、轮次并发布，返回 (roundId, 按门店编码排序的任务)"""
    ub.call("PUT", "/gs/config", admin, {**CONFIG_BASE, "auditSteps": steps or STEPS_ONE, "qcSampleRate": 0, "passLine": 60,
                                         **(extra_config or {})}, headers=in_qa)
    ub.call("POST", "/gs/project", admin, {"projectName": f"QA{name}{tag}"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA{name}{tag}", admin, headers=in_qa)
    pid = rows(t)[0]["projectId"]
    _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": pid, "questionnaireName": f"QA{name}问卷{tag}",
                                                       "scoreMode": "pass_rate", "schema": report_schema()}, headers=in_qa)
    qid = data(t)
    ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin,
            {"answers": {"q_greet": "o1", "q_words": ["a"], "q_rate": 3, "q_photo": 8, "q_ck": {"judged": 5}}}, headers=in_qa)
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    vid = (data(t) or {}).get("versionId")
    if not vid:
        sys.exit(f"问卷发布失败：{t[:300]}")
    for code, region in store_specs:
        ub.call("POST", "/gs/store", admin, {"storeCode": code, "storeName": f"{name}门店{code}", "city": "南京", "region": region}, headers=in_qa)
    _, t = ub.call("POST", "/gs/round", admin, {"projectId": pid, "roundName": f"QA{name}轮{tag}", "versionId": vid,
                                               "startDate": "2026-12-15", "endDate": "2027-01-15", "admissionRequired": False}, headers=in_qa)
    rid = data(t)
    upload(f"/gs/round/{rid}/stores/import", admin, "l.xlsx", make_xlsx([["门店编码", "基准价"]] + [[c, price] for c, _ in store_specs]),
           {"mode": "replace"}, in_qa)
    _, t = ub.call("POST", f"/gs/round/{rid}/publish", admin, headers=in_qa)
    if ub.body_code(t) != 200:
        sys.exit(f"发布轮次失败：{t[:200]}")
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    return qid, rid, sorted(rows(t), key=lambda x: x["storeCode"])


def release_task(admin, in_qa, task, rate=4, visitor=None):
    """派给一个新的已认证访问员（或指定访问员），填写、提交、AI 判定、CK 判定后放行；返回 (总分, 访问员编号)"""
    ub.call("POST", "/gs/review/dev/ai-mode", admin, {"mode": "ok"}, headers=in_qa)
    if visitor:
        token, vid_ = visitor
    else:
        _, token, vid_ = verified_visitor(admin)
    ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": task["taskId"], "visitorIds": [vid_]}, headers=in_qa)
    _, t = vcall("GET", "/gs/m/invitations", token)
    inv = [i for i in (data(t) or []) if str(i.get("taskId")) == str(task["taskId"]) and i["status"] == "sent"][0]
    vcall("POST", f"/gs/m/invitations/{inv['invitationId']}/accept", token)
    ub.call("POST", f"/gs/dispatch/invitations/{inv['invitationId']}/select", admin, headers=in_qa)
    answer_steps(token, task, q_greet="o1", q_words=["a"], q_rate=rate,
                 q_photo=("door.png", PNG_HEAD + os.urandom(300), "image/png"), q_audio=None)
    t = submit_finished(token, task)
    if ub.body_code(t) != 200:
        sys.exit(f"提交失败：{t[:200]}")
    for _ in range(40):
        _, t = ub.call("GET", f"/gs/review/tasks/{task['taskId']}", admin, headers=in_qa)
        q = next((x for x in (data(t) or {}).get("questions", []) if x.get("questionKey") == "q_photo"), {})
        if (q.get("ai") or {}).get("status") == "ok":
            break
        time.sleep(0.5)
    ub.call("PUT", f"/gs/review/tasks/{task['taskId']}/judgements", admin,
            {"step": "ck", "items": [{"questionKey": "q_ck", "judged": 6}]}, headers=in_qa)
    _, t = ub.call("POST", f"/gs/review/tasks/{task['taskId']}/pass", admin, {"step": "ck"}, headers=in_qa)
    if ub.body_code(t) != 200:
        sys.exit(f"放行失败：{t[:200]}")
    _, t = ub.call("GET", f"/gs/review/tasks/{task['taskId']}/reports", admin, headers=in_qa)
    return float((data(t) or [{}])[0].get("total")), vid_


def new_customer(admin, in_qa, tag, store_ids, appeal="1"):
    name = f"qacu{tag}{random.randint(10, 99)}"
    ub.call("POST", "/gs/customer", admin, {"userName": name, "nickName": "QA客户", "password": QA_PASSWORD,
                                           "phonenumber": "137" + str(random.randint(10000000, 99999999)),
                                           "email": f"{name}@example.com", "accountKind": "sub", "audioAllowed": "0",
                                           "attachmentAllowed": "1", "appealAllowed": appeal}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/customer/list?pageNum=1&pageSize=50&userName={name}", admin, headers=in_qa)
    cid = [r for r in rows(t) if r.get("userName") == name][0]["userId"]
    ub.call("PUT", "/gs/customer/stores", admin, {"userIds": [cid], "storeIds": store_ids, "mode": "replace"}, headers=in_qa)
    return ub.login(name, QA_PASSWORD, tenant_code=ub.QA_TENANT_CODE), cid


def store_ids_of(admin, in_qa, codes):
    out = []
    for c in codes:
        _, t = ub.call("GET", f"/gs/store/list?pageNum=1&pageSize=50&storeCode={c}", admin, headers=in_qa)
        out += [r["storeId"] for r in rows(t) if r["storeCode"] == c]
    return out


# ---------------------------------------------------------------- B13

def b13():
    """申诉：状态机全部路径、同一报告只能一个未关闭申诉、窗口期、权限、改分生成新版本且任务与结算不变。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    tag = str(random.randint(100000, 999999))
    codes = [f"A{tag}{i}" for i in range(5)]
    qid, rid, tasks = setup_release_round(admin, in_qa, tag, "申诉", [(c, "华东") for c in codes])
    t0, t1, t2, t3, t4 = tasks
    total0, v0 = release_task(admin, in_qa, t0, rate=4)
    stats_before = dev_sql(f"select completed_count from gs_visitor where visitor_id = {v0}").strip()
    release_task(admin, in_qa, t1, rate=3)
    release_task(admin, in_qa, t2, rate=3)
    release_task(admin, in_qa, t4, rate=3)
    # t3 不放行（停在待分配）
    cust, cid = new_customer(admin, in_qa, tag, store_ids_of(admin, in_qa, codes[:4]))
    cust_noappeal, _ = new_customer(admin, in_qa, tag, store_ids_of(admin, in_qa, codes[:1]), appeal="0")
    ch = {"X-Tenant-Code": ub.QA_TENANT_CODE}

    def submit(token, task, content="第 3 题评分与录音不符"):
        _, t = ub.call("POST", "/gs/appeal", token, {"taskId": task["taskId"], "content": content}, headers=ch)
        return t

    def aid_of(t):
        d = data(t)
        return d.get("appealId") if isinstance(d, dict) else d

    def staff(op, aid, body=None):
        _, t = ub.call("POST", f"/gs/appeal/{aid}/{op}", admin, body or {}, headers=in_qa)
        return t

    def cust_op(op, aid):
        _, t = ub.call("POST", f"/gs/appeal/{aid}/{op}", cust, {}, headers=ch)
        return t

    def status_of(aid):
        _, t = ub.call("GET", f"/gs/appeal/{aid}", admin, headers=in_qa)
        return (data(t) or {}).get("status"), data(t) or {}

    _, t = ub.call("GET", f"/gs/report/tasks/{t0['taskId']}", cust, headers=ch)
    ap = (data(t) or {}).get("appeal") or {}
    check("B13-1 报告详情显示可以申诉与申诉期截止时间", ap.get("canAppeal") is True and ap.get("windowEnd"), str(ap)[:160])

    # 路径一：提交 → 受理 → 核查 → 改分 → 确认结案
    t = submit(cust, t0)
    aid = aid_of(t)
    t_dup = submit(cust, t0)
    check("B13-2 客户发起申诉；同一份报告同时只能有一个未关闭的申诉", ub.body_code(t) == 200 and aid and ub.body_code(t_dup) != 200,
          f"{t[:80]} / {t_dup[:80]}")
    bad_early = staff("adjust", aid, {"note": "x", "items": [{"questionKey": "q_ck", "judged": 9}]})
    t_c = cust_op("accept", aid)
    check("B13-3 非法转移被拒：未核查不能改分；客户不能调员工操作", ub.body_code(bad_early) != 200 and ub.body_code(t_c) != 200,
          f"{bad_early[:80]} / {t_c[:80]}")
    staff("accept", aid)
    s1, _ = status_of(aid)
    staff("check", aid, {"note": "已核对录音，第 3 题确有偏差"})
    s2, d2 = status_of(aid)
    check("B13-4 受理后营运核查中，核查完成后待 AM 裁定", s1 == "ops_checking" and s2 == "pending_am" and d2.get("opsNote"), f"{s1} {s2}")
    _, tcv = ub.call("GET", f"/gs/appeal/{aid}", cust, headers=ch)
    cv = data(tcv) or {}
    check("B13-4b 客户看不到内部核查备注、处理人与可调整题目", not cv.get("opsNote") and not cv.get("opsByName")
          and not cv.get("adjustable") and cv.get("status") == "pending_am", str({k: cv.get(k) for k in ("opsNote", "opsByName", "adjustable")}))
    items = [{"questionKey": "q_ck", "judged": 10, "comment": "申诉成立"}, {"questionKey": "q_rate", "value": 5}]
    _, pv = ub.call("POST", f"/gs/appeal/{aid}/preview", admin, {"note": "预览", "items": items}, headers=in_qa)
    _, tr = ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin,
                    {"answers": {"q_greet": "o1", "q_words": ["a"], "q_rate": 5, "q_photo": {"judged": 8}, "q_ck": {"judged": 10}}}, headers=in_qa)
    expect = float((data(tr) or {}).get("total"))
    _, rp = ub.call("GET", f"/gs/review/tasks/{t0['taskId']}/reports", admin, headers=in_qa)
    check("B13-5 改分预览给出新总分且不保存", float((data(pv) or {}).get("total") or -1) == expect and len(data(rp) or []) == 1,
          f"{pv[:120]} 期望 {expect}")
    t = staff("adjust", aid, {"note": "申诉成立，调整两题", "items": items})
    s3, d3 = status_of(aid)
    _, rp = ub.call("GET", f"/gs/review/tasks/{t0['taskId']}/reports", admin, headers=in_qa)
    vers = sorted(data(rp) or [], key=lambda r: r.get("versionNo"))
    check("B13-6 改分生成报告版本 2：来源为申诉、总分与引擎一致，版本 1 保留",
          ub.body_code(t) == 200 and s3 == "adjusted" and d3.get("newVersionNo") == 2 and len(vers) == 2
          and vers[1].get("source") == "appeal" and float(vers[1].get("total")) == expect and float(vers[0].get("total")) == total0,
          f"{t[:80]} / {vers}")
    _, tk = ub.call("GET", f"/gs/task/{t0['taskId']}", admin, headers=in_qa)
    out = dev_sql(f"select count(*) from gs_settlement_item where task_id = {t0['taskId']} and amount = 100")
    stats_after = dev_sql(f"select completed_count from gs_visitor where visitor_id = {v0}").strip()
    check("B13-7 改分后任务仍为已放行，结算条目与访问员完成数不变", (data(tk) or {}).get("status") == "released" and out.strip() == "1"
          and stats_after == stats_before, f"{out.strip()} 完成数 {stats_before} -> {stats_after}")
    _, t = ub.call("GET", f"/gs/report/tasks/{t0['taskId']}", cust, headers=ch)
    check("B13-8 客户的报告默认显示新版本", (data(t) or {}).get("versionNo") == 2 and float((data(t) or {}).get("total") or -1) == expect,
          f"{(data(t) or {}).get('versionNo')} {(data(t) or {}).get('total')}")
    t_new = submit(cust, t0)
    t = cust_op("confirm", aid)
    s4, _ = status_of(aid)
    check("B13-9 裁定后客户确认结案；结案前不能再次申诉", ub.body_code(t_new) != 200 and ub.body_code(t) == 200 and s4 == "closed",
          f"{t_new[:60]} / {s4}")
    t = submit(cust, t0, "补充申诉")
    aid_again = aid_of(t)
    check("B13-10 关闭后在窗口内可以再次申诉", ub.body_code(t) == 200 and aid_again, t[:100])
    staff("close", aid_again, {"reason": "与上次申诉重复"})
    s5, d5 = status_of(aid_again)
    check("B13-11 员工可以直接关闭申诉", s5 == "closed" and d5.get("closeReason") == "与上次申诉重复", f"{s5}")

    # 路径二：驳回
    t = submit(cust, t1)
    aid1 = aid_of(t)
    staff("accept", aid1)
    staff("check", aid1, {"note": "核查无误"})
    t = staff("reject", aid1, {"note": "评分符合标准"})
    s6, _ = status_of(aid1)
    t2c = cust_op("confirm", aid1)
    s7, _ = status_of(aid1)
    _, rp = ub.call("GET", f"/gs/review/tasks/{t1['taskId']}/reports", admin, headers=in_qa)
    check("B13-12 驳回路径：驳回不生成新版本，客户确认后结案", ub.body_code(t) == 200 and s6 == "rejected" and s7 == "closed"
          and len(data(rp) or []) == 1, f"{s6} {s7}")

    # 路径三：客户撤回；营运核查中也可以撤回，待裁定时不能撤回
    t = submit(cust, t2)
    aid2 = aid_of(t)
    staff("accept", aid2)
    t = cust_op("withdraw", aid2)
    s8, d8 = status_of(aid2)
    check("B13-13 营运核查中客户可以撤回", ub.body_code(t) == 200 and s8 == "closed" and "撤回" in (d8.get("closeReason") or ""), f"{s8}")
    t = submit(cust, t2)
    aid3 = aid_of(t)
    staff("accept", aid3)
    staff("check", aid3, {"note": "待裁定"})
    t = cust_op("withdraw", aid3)
    check("B13-14 待 AM 裁定时客户不能撤回", ub.body_code(t) != 200, t[:100])
    staff("close", aid3, {"reason": "清理"})

    # 别的客户：同门店但不是发起人不能撤回；未授权门店的工单看不到
    cust_other, _ = new_customer(admin, in_qa, tag, store_ids_of(admin, in_qa, codes[2:3]))
    t = submit(cust, t2, "同门店他人撤回测试")
    aid_o = aid_of(t)
    _, tw = ub.call("POST", f"/gs/appeal/{aid_o}/withdraw", cust_other, {}, headers=ch)
    cust_far, _ = new_customer(admin, in_qa, tag, store_ids_of(admin, in_qa, codes[4:5]))
    _, tg = ub.call("GET", f"/gs/appeal/{aid_o}", cust_far, headers=ch)
    check("B13-14b 非发起人不能撤回；未授权门店的客户按编号也看不到工单", ub.body_code(tw) != 200 and "发起人" in tw
          and ub.body_code(tg) != 200, f"{tw[:80]} / {tg[:80]}")
    staff("close", aid_o, {"reason": "清理"})

    # 自动结案：裁定后超过天数未确认
    t = submit(cust, t2, "自动结案测试")
    aid_auto = aid_of(t)
    staff("accept", aid_auto)
    staff("check", aid_auto, {"note": "核查"})
    staff("reject", aid_auto, {"note": "驳回"})
    _, tj = ub.call("POST", "/gs/dispatch/jobs/run?appealDays=0", admin, headers=in_qa)
    sa, da = status_of(aid_auto)
    check("B13-14c 裁定后超期未确认的工单由定时任务自动结案", sa == "closed" and "自动" in (da.get("closeReason") or ""), f"{sa} {tj[:120]}")

    # 拦截
    t_a = submit(cust_noappeal, t0)
    t_b = submit(cust, t3)
    t_c = submit(cust, t4)
    t_d = ub.call("POST", "/gs/appeal", admin, {"taskId": t1["taskId"], "content": "员工发起"}, headers=in_qa)[1]
    check("B13-15 没有申诉权限、任务未放行、门店未授权、员工发起都被拒（原因各自正确）",
          "权限" in t_a and "报告不存在" in t_b and "报告不存在" in t_c and "客户" in t_d,
          " / ".join(x[:50] for x in (t_a, t_b, t_c, t_d)))
    dev_sql(f"update gs_task set released_time = now() - interval '8 days' where task_id = {t1['taskId']}")
    t = submit(cust, t1)
    _, tr = ub.call("GET", f"/gs/report/tasks/{t1['taskId']}", cust, headers=ch)
    check("B13-16 超过申诉期（放行后 7 天）不能提交，报告详情显示原因", ub.body_code(t) != 200
          and ((data(tr) or {}).get("appeal") or {}).get("canAppeal") is False, f"{t[:80]} / {str((data(tr) or {}).get('appeal'))[:100]}")

    # 并发提交
    import threading
    res = []
    ths = [threading.Thread(target=lambda: res.append(submit(cust, t2, "并发申诉"))) for _ in range(2)]
    for th in ths:
        th.start()
    for th in ths:
        th.join()
    check("B13-17 并发提交同一份报告只成功一次", sum(1 for x in res if ub.body_code(x) == 200) == 1, " / ".join(x[:60] for x in res))

    _, vtoken, _ = verified_visitor(admin)
    status, t = vcall("GET", "/gs/appeal/list?pageNum=1&pageSize=10", vtoken)
    check("B13-18 访问员不能调申诉接口", denied(status, t), f"HTTP {status} {t[:80]}")


# ---------------------------------------------------------------- B14

def b14():
    """结算与完结：同人多价与补偿汇总、批次与重复导出、补偿校验、访问员看结算、完结前置条件、附件清理、并发生成批次。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    tag = str(random.randint(100000, 999999))
    codes = [f"S{tag}{i}" for i in range(4)]
    # 关掉“6 个月内不能重复做同一项目”，让同一访问员承接两家店
    qid, rid, tasks = setup_release_round(admin, in_qa, tag, "结算", [(c, "华东") for c in codes], extra_config={"repeatLimitMonths": 0})
    t0, t1, t2, t3 = tasks

    _, t = ub.call("POST", f"/gs/task/{t0['taskId']}/price", admin, {"newPrice": 150, "reason": "偏远门店"}, headers=in_qa)
    adj = data(t) or {}
    if not adj.get("applied"):
        ub.call("POST", f"/gs/task/price/{adj.get('adjustId')}/approve", approver_token(admin), {"remark": "同意"}, headers=in_qa)
    mobile_v, token_v, vid_v = verified_visitor(admin)
    release_task(admin, in_qa, t0, visitor=(token_v, vid_v))
    release_task(admin, in_qa, t1, visitor=(token_v, vid_v))
    ub.call("POST", f"/gs/task/{t2['taskId']}/cancel", admin, {"reason": "门店关闭"}, headers=in_qa)

    _, t = ub.call("POST", "/gs/settlement/compensations", admin, {"taskId": t0["taskId"], "visitorId": vid_v, "amount": 20, "reason": "交通补贴"}, headers=in_qa)
    comp_id = data(t) if not isinstance(data(t), dict) else (data(t) or {}).get("itemId")
    check("B14-1 给承接人加手工补偿", ub.body_code(t) == 200, t[:120])
    _, other_tok, other_vid = verified_visitor(admin)
    bad = [ub.call("POST", "/gs/settlement/compensations", admin, b, headers=in_qa)[1] for b in (
        {"taskId": t0["taskId"], "visitorId": vid_v, "amount": 0, "reason": "零元"},
        {"taskId": t0["taskId"], "visitorId": vid_v, "amount": 10, "reason": ""},
        {"taskId": t0["taskId"], "visitorId": other_vid, "amount": 10, "reason": "没承接过"})]
    check("B14-2 补偿校验：金额、原因必填，不能给没承接过的访问员", all(ub.body_code(x) != 200 for x in bad), " / ".join(x[:50] for x in bad))
    out = dev_sql(f"select count(*) from gs_settlement_item where task_id = {t2['taskId']}")
    check("B14-3 已取消的任务没有结算条目", out.strip() == "0", out.strip())

    _, t = ub.call("GET", f"/gs/settlement/items?roundId={rid}&pageNum=1&pageSize=50", admin, headers=in_qa)
    items = [r for r in rows(t) if str(r.get("visitorId")) == str(vid_v)]
    amounts = sorted(float(r.get("amount")) for r in items)
    check("B14-4 结算条目：放行时的最终单价 150、100，补偿 20", amounts == [20.0, 100.0, 150.0], f"{amounts}")
    _, t = ub.call("GET", f"/gs/settlement/pending?roundId={rid}", admin, headers=in_qa)
    check("B14-5 生成前预览待结算条目数、访问员数与金额", (data(t) or {}).get("itemCount") == 3 and (data(t) or {}).get("visitorCount") == 1
          and float((data(t) or {}).get("totalAmount") or 0) == 270, t[:160])

    # 并发生成：两个请求同时为本轮生成工资表，条目不重复入表
    import threading
    res = []
    ths = [threading.Thread(target=lambda: res.append(ub.call("POST", "/gs/settlement/batches", admin, {"roundId": rid, "remark": "并发"}, headers=in_qa)[1]))
           for _ in range(2)]
    for th in ths:
        th.start()
    for th in ths:
        th.join()
    oks = [x for x in res if ub.body_code(x) == 200]
    check("B14-6 并发生成工资表只成功一次，另一请求报没有待结算条目", len(oks) == 1 and any("没有待结算" in x for x in res if ub.body_code(x) != 200),
          " / ".join(x[:80] for x in res))
    batch = data(oks[0]) if oks else {}
    bid = batch.get("batchId") if isinstance(batch, dict) else batch
    _, t = ub.call("GET", f"/gs/settlement/batches/{bid}", admin, headers=in_qa)
    bd = data(t) or {}
    vrow = [v for v in bd.get("visitors", []) if str(v.get("visitorId")) == str(vid_v)]
    check("B14-7 批次按访问员汇总：条目 3、任务 250、补偿 20、合计 270", vrow and vrow[0].get("itemCount") == 3
          and float(vrow[0].get("taskAmount")) == 250 and float(vrow[0].get("compensationAmount")) == 20 and float(vrow[0].get("total")) == 270
          and float(bd.get("totalAmount")) == 270, str(vrow)[:200])
    check("B14-7b 员工在品牌租户里操作，操作人姓名能翻译出来（员工属于默认租户）", bd.get("createByName") == "admin", str(bd.get("createByName")))
    _, t = ub.call("GET", f"/gs/settlement/items?roundId={rid}&pageNum=1&pageSize=50", admin, headers=in_qa)
    check("B14-8 生成后条目全部转为已出表并记批次号", all(r.get("status") == "exported" and r.get("batchNo") for r in rows(t) if str(r.get("visitorId")) == str(vid_v)),
          t[:160])
    _, t = ub.call("POST", "/gs/settlement/batches", admin, {"roundId": rid}, headers=in_qa)
    check("B14-9 再次生成时报没有待结算的条目", ub.body_code(t) != 200 and "没有待结算" in t, t[:100])
    st1, x1 = download(f"/gs/settlement/batches/{bid}/export", admin, in_qa)
    st2, x2 = download(f"/gs/settlement/batches/{bid}/export", admin, in_qa)
    sheets = 0
    if st1 == 200 and x1[:2] == b"PK":
        with zipfile.ZipFile(io.BytesIO(x1)) as z:
            sheets = len([n for n in z.namelist() if n.startswith("xl/worksheets/sheet")])
    check("B14-10 批次导出两个工作表，重复下载内容一致（行数相同）", sheets == 2 and st2 == 200 and xlsx_rows(x1) == xlsx_rows(x2), f"{st1} sheets={sheets}")
    _, t = ub.call("DELETE", f"/gs/settlement/compensations/{comp_id}", admin, headers=in_qa)
    check("B14-11 已出表的补偿不能删除", ub.body_code(t) != 200, t[:100])

    _, t = vcall("GET", "/gs/m/settlements", token_v)
    mine = data(t) or {}
    my_amounts = sorted(float(i.get("amount")) for i in mine.get("items", []) if i.get("roundName") and str(tag) in i.get("roundName"))
    _, t2s = vcall("GET", "/gs/m/settlements", other_tok)
    others = [i for i in (data(t2s) or {}).get("items", []) if str(tag) in (i.get("roundName") or "")]
    check("B14-12 访问员看到自己的结算条目与状态，看不到别人的", my_amounts == [20.0, 100.0, 150.0]
          and all(i.get("status") == "exported" for i in mine.get("items", []) if str(tag) in (i.get("roundName") or "")) and not others,
          f"{my_amounts} / 他人 {len(others)}")

    # 到店后被撤回的访问员：有答卷即可补偿；从没开始填写的不行
    _, wtok, wvid = verified_visitor(admin)
    ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": t3["taskId"], "visitorIds": [wvid]}, headers=in_qa)
    _, t = vcall("GET", "/gs/m/invitations", wtok)
    inv = [i for i in (data(t) or []) if str(i.get("taskId")) == str(t3["taskId"]) and i["status"] == "sent"][0]
    vcall("POST", f"/gs/m/invitations/{inv['invitationId']}/accept", wtok)
    ub.call("POST", f"/gs/dispatch/invitations/{inv['invitationId']}/select", admin, headers=in_qa)
    vcall("PUT", f"/gs/m/tasks/{t3['taskId']}/answers", wtok,
          {"items": [{"questionKey": "q_greet", "value": "o1", "clientTime": int(time.time() * 1000)}]})
    ub.call("POST", f"/gs/task/{t3['taskId']}/withdraw", admin, {"reason": "到店后门店拒访"}, headers=in_qa)
    _, t = ub.call("POST", "/gs/settlement/compensations", admin, {"taskId": t3["taskId"], "visitorId": wvid, "amount": 30, "reason": "到店交通费"}, headers=in_qa)
    check("B14-12b 到店开始填写后被撤回的访问员可以补偿", ub.body_code(t) == 200, t[:120])

    # 完结前置条件
    ub.call("PUT", f"/gs/round/{rid}/closing", admin, headers=in_qa)
    _, t = ub.call("PUT", f"/gs/round/{rid}/finish", admin, headers=in_qa)
    check("B14-13 有未完成的任务时不能完结", ub.body_code(t) != 200, t[:120])
    ub.call("POST", f"/gs/task/{t3['taskId']}/cancel", admin, {"reason": "收尾取消"}, headers=in_qa)
    cust, _ = new_customer(admin, in_qa, tag, store_ids_of(admin, in_qa, codes[:1]))
    _, t = ub.call("POST", "/gs/appeal", cust, {"taskId": t0["taskId"], "content": "完结前申诉"}, headers={"X-Tenant-Code": ub.QA_TENANT_CODE})
    aid = (data(t) or {}).get("appealId") if isinstance(data(t), dict) else data(t)
    _, t = ub.call("PUT", f"/gs/round/{rid}/finish", admin, headers=in_qa)
    check("B14-14 有未关闭的申诉时不能完结，原因写明申诉", ub.body_code(t) != 200 and "申诉" in t, t[:160])
    # 多项原因：再造一个未完成的任务不行（已收尾），改为同时检查申诉与窗口两项并列
    reasons = (parse(t).get("msg") or "").split("\n")
    check("B14-14b 多项原因逐行列出（未关闭申诉、申诉期未过）", len([r for r in reasons if r.strip()]) >= 3, str(reasons)[:200])
    ub.call("POST", f"/gs/appeal/{aid}/close", admin, {"reason": "完结前清理"}, headers=in_qa)
    _, t = ub.call("PUT", f"/gs/round/{rid}/finish", admin, headers=in_qa)
    check("B14-15 申诉窗口未过时不能完结", ub.body_code(t) != 200 and ("申诉期" in t or "窗口" in t), t[:160])
    dev_sql(f"update gs_task set released_time = now() - interval '8 days' where round_id = {rid} and status = 'released'")
    _, t = ub.call("PUT", f"/gs/round/{rid}/finish", admin, headers=in_qa)
    _, tr = ub.call("GET", f"/gs/round/{rid}", admin, headers=in_qa)
    check("B14-16 条件全部满足后可以完结", ub.body_code(t) == 200 and (data(tr) or {}).get("status") == "finished", f"{t[:100]} / {tr[:100]}")

    # 附件清理：t0 放行满 7 个月，t1 放行 8 天
    dev_sql(f"update gs_task set released_time = now() - interval '7 months' where task_id = {t0['taskId']}")
    _, tj = ub.call("POST", "/gs/dispatch/jobs/run?retentionDays=180", admin, headers=in_qa)

    def photo_url(task):
        _, t = ub.call("GET", f"/gs/report/tasks/{task['taskId']}", admin, headers=in_qa)
        qs = {q.get("questionKey"): q for m in (data(t) or {}).get("modules", []) for q in m.get("questions", [])}
        atts = qs.get("q_photo", {}).get("attachments") or []
        if not atts:
            return None, "没有附件"
        _, u = ub.call("GET", f"/gs/report/attachments/{atts[0]['attachmentId']}/url", admin, headers=in_qa)
        return atts[0], u
    a0, u0 = photo_url(t0)
    st0 = dev_sql(f"select status from gs_attachment where task_id = {t0['taskId']} and question_key = 'q_photo'").strip()
    a1, u1 = photo_url(t1)
    check("B14-17 满保存期限的附件被清理，取地址时提示已清理；未满期限的不动",
          (data(tj) or {}).get("attachmentsCleared", 0) >= 1 and ub.body_code(u0) != 200 and "清理" in u0 and ub.body_code(u1) == 200
          and st0 == "cleared" and a0 and a0.get("cleared") is True, f"{tj[:100]} / {u0[:80]} / {u1[:60]} / {st0}")

    _, vt, _ = verified_visitor(admin)
    status, t = vcall("GET", "/gs/settlement/items?pageNum=1&pageSize=10", vt)
    check("B14-18 访问员不能调结算管理接口", denied(status, t), f"HTTP {status} {t[:80]}")


# ---------------------------------------------------------------- 端到端（B15）

def e2e():
    """一个完整项目走完零版全流程的 5 个阶段：准备、执行、审核、交付、结算。全程走接口，只有“等 7 天申诉期”用改库模拟。"""
    admin = ub.admin_token()
    qa_tid = ub.find_qa_tenant(admin)["tenantId"]
    in_qa = {"X-Tenant-Dynamic": qa_tid}
    ch = {"X-Tenant-Code": ub.QA_TENANT_CODE}
    tag = str(random.randint(100000, 999999))

    # ---- 阶段一：项目准备（门店导入、问卷设计发布、执行配置、轮次与名单）
    codes = [f"E{tag}{i}" for i in range(2)]
    xlsx = make_xlsx([["门店编码", "门店名称", "省份", "城市", "大区", "小区", "地址"],
                      [codes[0], "端到端门店甲", "江苏", "南京", "华东", "南京一区", "中山路 1 号"],
                      [codes[1], "端到端门店乙", "北京", "北京", "华北", "北京一区", "长安街 2 号"]])
    _, t = upload("/gs/store/importData", admin, "stores.xlsx", xlsx, {"updateSupport": "false"}, in_qa)
    check("E2E-1 门店 Excel 导入", ub.body_code(t) == 200, t[:120])
    ub.call("PUT", "/gs/config", admin, {**CONFIG_BASE, "auditSteps": STEPS_TWO, "qcSampleRate": 100, "passLine": 60}, headers=in_qa)
    ub.call("POST", "/gs/project", admin, {"projectName": f"QA端到端{tag}", "contractInfo": "零版验收"}, headers=in_qa)
    _, t = ub.call("GET", f"/gs/project/list?pageNum=1&pageSize=50&projectName=QA端到端{tag}", admin, headers=in_qa)
    pid = rows(t)[0]["projectId"]
    _, t = ub.call("POST", "/gs/questionnaire", admin, {"projectId": pid, "questionnaireName": f"QA端到端问卷{tag}", "scoreMode": "pass_rate"}, headers=in_qa)
    qid = data(t)
    ub.call("PUT", f"/gs/questionnaire/{qid}/draft", admin, {"schema": dictation_schema()}, headers=in_qa)
    ub.call("POST", f"/gs/questionnaire/{qid}/trial", admin,
            {"answers": {"q_greet": "o1", "q_words": ["a"], "q_rate": 3, "q_photo": 8, "q_ck": {"judged": 5}, "q_story": {"judged": 4}}}, headers=in_qa)
    _, t = ub.call("POST", f"/gs/questionnaire/{qid}/publish", admin, headers=in_qa)
    vid = (data(t) or {}).get("versionId")
    check("E2E-2 问卷保存草稿、试填、发布", bool(vid), t[:120])
    _, t = ub.call("POST", "/gs/round", admin, {"projectId": pid, "roundName": f"QA端到端轮{tag}", "versionId": vid,
                                               "startDate": "2026-12-15", "endDate": "2027-01-15", "admissionRequired": True}, headers=in_qa)
    rid = data(t)
    _, t1 = upload(f"/gs/round/{rid}/stores/import", admin, "l.xlsx", make_xlsx([["门店编码", "基准价"], [codes[0], "120"], [codes[1], "100"]]),
                   {"mode": "replace"}, in_qa)
    _, t2 = ub.call("POST", f"/gs/round/{rid}/publish", admin, headers=in_qa)
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    tasks = sorted(rows(t), key=lambda x: x["storeCode"])
    check("E2E-3 轮次导入名单并发布，生成 2 个单店任务", ub.body_code(t1) == 200 and ub.body_code(t2) == 200 and len(tasks) == 2,
          f"{t1[:60]} / {t2[:60]}")

    # ---- 阶段二：访问员执行（注册认证、受邀承接、准入、填写、口述、上传、提交）
    ub.call("POST", "/gs/review/dev/ai-mode", admin, {"mode": "ok"}, headers=in_qa)
    ub.call("POST", "/gs/review/dev/speech-mode", admin, {"mode": "ok"}, headers=in_qa)
    visitors = []
    for task in tasks:
        mobile, token = new_visitor()
        submit_auth(token, random_id_card())
        v = find_visitor(admin, mobile)
        ub.call("POST", f"/gs/visitor/{v['visitorId']}/approve", admin)
        visitors.append((mobile, token, v["visitorId"]))
        ub.call("POST", "/gs/dispatch/invite", admin, {"taskId": task["taskId"], "visitorIds": [v["visitorId"]]}, headers=in_qa)
        _, t = vcall("GET", "/gs/m/invitations", token)
        inv = [i for i in (data(t) or []) if str(i.get("taskId")) == str(task["taskId"])][0]
        vcall("POST", f"/gs/m/invitations/{inv['invitationId']}/accept", token)
        ub.call("POST", f"/gs/dispatch/invitations/{inv['invitationId']}/select", admin, headers=in_qa)
        ub.call("POST", "/gs/dispatch/admissions", admin, {"roundId": rid, "visitorId": v["visitorId"]}, headers=in_qa)
    _, t = vcall("GET", "/gs/m/tasks", visitors[0][1])
    mine = [x for x in (data(t) or []) if str(x["taskId"]) == str(tasks[0]["taskId"])]
    check("E2E-4 访问员注册认证、受邀接受、前台确认与准入后任务待执行", mine and mine[0].get("visitorStatus") == "ready", str(mine)[:120])

    for idx, (task, (mobile, token, _vid)) in enumerate(zip(tasks, visitors)):
        answer_steps(token, task, q_greet="o1", q_words=["a", "b"])
        r = vupload("/gs/m/dictations", token, {"taskId": task["taskId"], "questionKey": "q_story", "durationSec": 20},
                    "a.wav", wav_bytes(), "audio/wav")[1]
        did = (data(r) or {}).get("dictationId")
        organized = "店员主动问候并介绍新品"
        for _ in range(40):
            _, d = vcall("GET", f"/gs/m/dictations/{did}", token)
            if (data(d) or {}).get("status") == "done":
                organized = (data(d) or {}).get("organized") or organized
                break
            time.sleep(0.5)
        answer_steps(token, task, q_story=organized, q_note=None, q_rate=5 - idx * 2,
                     q_photo=("door.png", PNG_HEAD + os.urandom(2000), "image/png"))
        t = submit_finished(token, task)
        if ub.body_code(t) != 200:
            sys.exit(f"提交失败：{t[:200]}")
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    check("E2E-5 两个任务都已提交进入评分中", all(r.get("status") == "scoring" for r in rows(t)), str([r.get("status") for r in rows(t)]))

    # ---- 阶段三：审核（AI 判定、CK 判定通过、QC 抽中后逐个放行）
    for task in tasks:
        for _ in range(40):
            _, t = ub.call("GET", f"/gs/review/tasks/{task['taskId']}", admin, headers=in_qa)
            q = next((x for x in (data(t) or {}).get("questions", []) if x.get("questionKey") == "q_photo"), {})
            if (q.get("ai") or {}).get("status") == "ok":
                break
            time.sleep(0.5)
        ub.call("PUT", f"/gs/review/tasks/{task['taskId']}/judgements", admin,
                {"step": "ck", "items": [{"questionKey": "q_ck", "judged": 7}, {"questionKey": "q_story", "judged": 4}]}, headers=in_qa)
        ub.call("POST", f"/gs/review/tasks/{task['taskId']}/pass", admin, {"step": "ck"}, headers=in_qa)
    _, t = ub.call("POST", "/gs/review/release-batch", admin, {"roundId": rid}, headers=in_qa)
    skipped = (data(t) or {}).get("skippedSampled")
    rel = [ub.call("POST", f"/gs/review/tasks/{task['taskId']}/release", admin, {"step": "qc"}, headers=in_qa)[1] for task in tasks]
    _, t = ub.call("GET", f"/gs/task/list?pageNum=1&pageSize=50&roundId={rid}", admin, headers=in_qa)
    check("E2E-6 AI 判定、CK 通过；抽检 100% 时批量放行跳过，逐个放行后全部已放行", skipped == 2
          and all(ub.body_code(x) == 200 for x in rel) and all(r.get("status") == "released" for r in rows(t)), f"{skipped} {[x[:40] for x in rel]}")

    # ---- 阶段四：交付（客户查看报告与汇总、申诉、改分生成新版本）
    cust, _ = new_customer(admin, in_qa, tag, store_ids_of(admin, in_qa, codes))
    _, t = ub.call("GET", f"/gs/report/tasks?roundId={rid}&pageNum=1&pageSize=50", cust, headers=ch)
    _, ts = ub.call("GET", f"/gs/report/summary?roundId={rid}&dimension=national", cust, headers=ch)
    nat = ((data(ts) or {}).get("rows") or [{}])[0]
    check("E2E-7 客户看到两家店的报告与全国汇总（完成率 100%）", len(rows(t)) == 2 and float(nat.get("completionRate") or 0) == 100.0,
          f"{len(rows(t))} {nat}")
    low = min(rows(t), key=lambda r: float(r.get("total")))
    _, t = ub.call("POST", "/gs/appeal", cust, {"taskId": low["taskId"], "content": "整洁度评分偏低，与现场照片不符"}, headers=ch)
    aid = (data(t) or {}).get("appealId") if isinstance(data(t), dict) else data(t)
    ub.call("POST", f"/gs/appeal/{aid}/accept", admin, {}, headers=in_qa)
    ub.call("POST", f"/gs/appeal/{aid}/check", admin, {"note": "核对照片"}, headers=in_qa)
    _, t = ub.call("POST", f"/gs/appeal/{aid}/adjust", admin, {"note": "申诉成立", "items": [{"questionKey": "q_rate", "value": 5}]}, headers=in_qa)
    _, tr = ub.call("GET", f"/gs/report/tasks/{low['taskId']}", cust, headers=ch)
    check("E2E-8 客户申诉、营运核查、AM 改分后客户看到报告版本 2 且分数提高", ub.body_code(t) == 200 and (data(tr) or {}).get("versionNo") == 2
          and float((data(tr) or {}).get("total")) > float(low.get("total")), f"{low.get('total')} -> {(data(tr) or {}).get('total')}")
    ub.call("POST", f"/gs/appeal/{aid}/confirm", cust, {}, headers=ch)

    # ---- 阶段五：结算（工资表批次、访问员看到收入、轮次完结）
    _, t = ub.call("POST", "/gs/settlement/batches", admin, {"roundId": rid, "remark": "端到端"}, headers=in_qa)
    b = data(t) or {}
    check("E2E-9 生成工资表：2 位访问员、合计 220（120 + 100），改分不影响金额", ub.body_code(t) == 200 and b.get("visitorCount") == 2
          and float(b.get("totalAmount")) == 220, t[:160])
    _, t = vcall("GET", "/gs/m/settlements", visitors[0][1])
    its = [i for i in (data(t) or {}).get("items", []) if str(tag) in (i.get("roundName") or "")]
    check("E2E-10 访问员在收入页看到已出表的结算", its and its[0].get("status") == "exported" and float(its[0].get("amount")) == 120, str(its)[:160])
    ub.call("PUT", f"/gs/round/{rid}/closing", admin, headers=in_qa)
    dev_sql(f"update gs_task set released_time = now() - interval '8 days' where round_id = {rid}")
    _, t = ub.call("PUT", f"/gs/round/{rid}/finish", admin, headers=in_qa)
    _, tr = ub.call("GET", f"/gs/round/{rid}", admin, headers=in_qa)
    check("E2E-11 申诉期过后轮次完结", ub.body_code(t) == 200 and (data(tr) or {}).get("status") == "finished", t[:120])


BATCHES = {"b1": b1, "b2": b2, "b3": b3, "b4": b4, "b5": b5, "b6": b6, "b7": b7, "b8": b8, "b9": b9, "b10": b10, "b11": b11, "b12": b12, "b13": b13, "b14": b14, "e2e": e2e}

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
