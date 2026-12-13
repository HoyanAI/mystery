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
    _, t = vcall("POST", "/gs/m/auth/register", body={"mobile": mobile, "smsCode": MOCK_SMS, "password": QA_PASSWORD,
                                                     "email": f"qa{mobile}@example.com"})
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


BATCHES = {"b1": b1, "b2": b2, "b3": b3}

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
