#!/usr/bin/env python3
"""
生产环境变量静态检查：只读一个 env 文件（KEY=VALUE，格式同 env-example.properties），不连任何服务，
不打印密钥值（只打印“已设置/未设置/长度”）。变量名以 application.yml、application-prod.yml 为准。

用法：
  python3 script/ops/prod_config_check.py <env 文件> [--example <env-example 路径>]
  python3 script/ops/prod_config_check.py --self-test

输出逐项“通过/不通过/提示”；有不通过项时退出码为 1。
"""
import argparse
import os
import re
import sys

DEFAULT_EXAMPLE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..",
                               "sparkone-admin", "src", "main", "resources", "env-example.properties")

# AGENTS.md 第 5 节列出的基线默认凭证
DEFAULT_CREDENTIALS = ["admin123", "ruoyi123", "pc123", "app123", "visitor-change-me"]
LOCAL_PATHS = ["/Users/", "C:\\", "C:/"]
PLACEHOLDER_RE = re.compile(r"您的|x{4,}|\*{3,}|change-me|changeme|<[^>]+>", re.IGNORECASE)

# 必填且不能为空的变量（说明）
REQUIRED = {
    "DB_URL": "数据库连接串",
    "DB_USERNAME": "数据库用户名",
    "DB_PASSWORD": "数据库密码",
    "REDIS_PASSWORD": "Redis 密码",
    "SA_TOKEN_JWT_SECRET": "JWT 签名密钥",
    "SOCIAL_STATE_SECRET": "社交登录 state 签名密钥",
    "MONITOR_USERNAME": "监控中心用户名（未配置时 /actuator/** 一律 401）",
    "MONITOR_PASSWORD": "监控中心密码",
    "OSS_ENDPOINT": "对象存储地址（GS_STORAGE_MODE=s3 时附件走它）",
    "OSS_ACCESS_KEY": "对象存储 AccessKey",
    "OSS_SECRET_KEY": "对象存储 SecretKey",
    "OSS_BUCKET": "对象存储桶",
}
MIN_SECRET_LEN = 32

# env-example 里有、但留空时默认值不适合生产的变量
UNSUITABLE_DEFAULTS = {
    "DB_URL": "默认指向 127.0.0.1:5433/sparkone",
    "APP_EXTERNAL_URL": "默认 http://localhost:80，生成的外链不可用",
    "OSS_ENDPOINT": "默认 oss.goservice.cn",
    "OSS_BUCKET": "默认桶名 sparkone",
    "GS_VISITOR_SMS_ENABLED": "默认 false，访问员无法短信注册",
    "GS_VISITOR_SMS_TEMPLATE": "默认空，无法发送短信",
    "GS_VISITOR_ID_HASH_KEY": "默认回退为字段加密密钥，应单独设置",
    "MAIL_ENABLED": "默认 false，不发邮件（报告与通知邮件不会发出）",
    "SSO_SYNC_ENABLED": "默认 false，按需开启",
    "API_DECRYPT_PUBLIC_KEY": "示例是仓库里公开的开发密钥，不可用于生产",
    "API_DECRYPT_PRIVATE_KEY": "示例是仓库里公开的开发密钥，不可用于生产",
}

PASS, FAIL, HINT = "通过", "不通过", "提示"


def parse_env(text):
    """解析 KEY=VALUE；忽略空行和 # 注释，支持 export 前缀与首尾引号。返回 {key: value}"""
    env = {}
    for line in text.splitlines():
        s = line.strip()
        if not s or s.startswith("#"):
            continue
        if s.startswith("export "):
            s = s[7:].strip()
        if "=" not in s:
            continue
        k, v = s.split("=", 1)
        k, v = k.strip(), v.strip()
        if len(v) >= 2 and v[0] == v[-1] and v[0] in "\"'":
            v = v[1:-1]
        if re.fullmatch(r"[A-Za-z0-9_.\-]+", k):
            env[k] = v
    return env


def example_keys(text):
    """env-example 里出现的变量名，含被注释掉的 `# KEY=` 行。返回 {key: 示例值}"""
    keys = dict(parse_env(text))
    for line in text.splitlines():
        m = re.match(r"#\s*([A-Z][A-Z0-9_]+)=(.*)$", line.strip())
        if m and m.group(1) not in keys:
            keys[m.group(1)] = m.group(2).strip()
    return keys


def describe(v):
    return "未设置" if not v else f"已设置，长度 {len(v)}"


def run_checks(env, example=None):
    """返回 [(级别, 项目, 说明)]。说明里不含变量的值"""
    res = []

    def add(level, name, msg):
        res.append((level, name, msg))

    def val(k):
        return env.get(k, "")

    # 1. 必填变量
    for k, why in REQUIRED.items():
        if not val(k):
            add(FAIL, k, f"未设置：{why}")
        else:
            add(PASS, k, describe(val(k)))
    for k in ("SA_TOKEN_JWT_SECRET", "SOCIAL_STATE_SECRET"):
        if val(k) and len(val(k)) < MIN_SECRET_LEN:
            add(FAIL, k + " 长度", f"{len(val(k))} 个字符，至少 {MIN_SECRET_LEN} 个")
    pw = val("MYBATIS_ENCRYPT_PASSWORD")
    n = len(pw.encode())
    if not pw:
        add(FAIL, "MYBATIS_ENCRYPT_PASSWORD", "未设置：缺失时应用拒绝启动")
    elif n not in (16, 24, 32):
        add(FAIL, "MYBATIS_ENCRYPT_PASSWORD", f"长度 {n} 字节，必须是 16、24 或 32")
    else:
        add(PASS, "MYBATIS_ENCRYPT_PASSWORD", f"已设置，长度 {n} 字节（一旦有加密数据入库不能更换，需单独备份）")
    hk = val("GS_VISITOR_ID_HASH_KEY")
    if not hk:
        add(FAIL, "GS_VISITOR_ID_HASH_KEY", "未设置或为空：空值会被当成空密钥，生产必须单独设置（openssl rand -hex 32）")
    elif len(hk) < MIN_SECRET_LEN:
        add(FAIL, "GS_VISITOR_ID_HASH_KEY", f"长度 {len(hk)}，至少 {MIN_SECRET_LEN} 个字符")
    elif hk == pw:
        add(FAIL, "GS_VISITOR_ID_HASH_KEY", "与 MYBATIS_ENCRYPT_PASSWORD 相同，应单独设置")
    else:
        add(PASS, "GS_VISITOR_ID_HASH_KEY", describe(hk))
    url = val("APP_EXTERNAL_URL")
    if not url:
        add(FAIL, "APP_EXTERNAL_URL", "未设置：默认 http://localhost:80")
    elif re.search(r"localhost|127\.0\.0\.1", url):
        add(FAIL, "APP_EXTERNAL_URL", "指向本机地址")
    else:
        add(PASS, "APP_EXTERNAL_URL", "已设置")
    if re.search(r"(//|@)(localhost|127\.0\.0\.1)[:/]", val("DB_URL")):
        add(HINT, "DB_URL", "数据库主机是本机地址，确认是生产库")

    # 2. 神访开关
    for k, allowed, why in (("GS_AI_MODE", {"off"}, "尚未接入真实 AI，生产必须 off"),
                            ("GS_SPEECH_MODE", {"off"}, "尚未接入真实语音服务，生产必须 off"),
                            ("GS_STORAGE_MODE", {"s3"}, "local 只存本机磁盘，仅开发测试")):
        v = val(k)
        if v == "" or v in allowed:
            add(PASS, k, "未设置（默认 " + sorted(allowed)[0] + "）" if v == "" else f"= {v}")
        else:
            add(FAIL, k, f"= {v}，{why}")
    sms = val("GS_VISITOR_SMS_ENABLED").lower()
    if sms != "true":
        add(FAIL, "GS_VISITOR_SMS_ENABLED", "必须为 true，否则访问员无法短信注册和登录（当前" + ("未设置" if sms == "" else "不是 true") + "）")
    else:
        add(PASS, "GS_VISITOR_SMS_ENABLED", "= true")
        if not val("GS_VISITOR_SMS_TEMPLATE"):
            add(FAIL, "GS_VISITOR_SMS_TEMPLATE", "启用短信后模板编号不能为空")
        else:
            add(PASS, "GS_VISITOR_SMS_TEMPLATE", describe(val("GS_VISITOR_SMS_TEMPLATE")))
    mocks = sorted(k for k, v in env.items() if re.search(r"mock", k, re.IGNORECASE) and v)
    if mocks:
        add(FAIL, "模拟配置", "出现模拟类配置项：" + "、".join(mocks) + "（生产不得配置 gs.visitor.sms.mock-code、gs.mail.mock 等）")
    else:
        add(PASS, "模拟配置", "没有 mock 类配置项")
    if val("GS_JOB_ENABLED").lower() == "false":
        add(FAIL, "GS_JOB_ENABLED", "= false，邀请过期与提醒等定时任务不会运行；只在排障时关闭")
    else:
        add(PASS, "GS_JOB_ENABLED", "未关闭")
    prof = val("SPRING_PROFILES_ACTIVE")
    if prof and "prod" not in prof:
        add(FAIL, "SPRING_PROFILES_ACTIVE", f"= {prof}，生产应为 prod")
    elif not prof:
        add(HINT, "SPRING_PROFILES_ACTIVE", "env 文件里未设置，确认启动参数里指定了 prod")
    if val("GS_STORAGE_LOCAL_DIR") and val("GS_STORAGE_MODE") in ("", "s3"):
        add(HINT, "GS_STORAGE_LOCAL_DIR", "已设置但存储模式是 s3，不会生效")

    # 3. 默认凭证、本机路径、占位值、与示例相同的敏感值
    hits_cred, hits_path, hits_ph, hits_same = [], [], [], []
    for k, v in env.items():
        if not v:
            continue
        if any(c in v for c in DEFAULT_CREDENTIALS):
            hits_cred.append(k)
        if any(p in v for p in LOCAL_PATHS):
            hits_path.append(k)
        if PLACEHOLDER_RE.search(v):
            hits_ph.append(k)
        if example and k in example and example[k] and example[k] == v and re.search(r"SECRET|PASSWORD|KEY", k):
            hits_same.append(k)
    add(FAIL if hits_cred else PASS, "默认凭证", ("含基线默认凭证的变量：" + "、".join(hits_cred)) if hits_cred else "没有出现默认凭证")
    add(FAIL if hits_path else PASS, "本机路径", ("含本机绝对路径的变量：" + "、".join(hits_path)) if hits_path else "没有出现本机绝对路径")
    add(FAIL if hits_ph else PASS, "占位值", ("值像示例占位符的变量：" + "、".join(sorted(set(hits_ph)))) if hits_ph else "没有出现示例占位值")
    add(FAIL if hits_same else PASS, "与示例相同", ("敏感变量与 env-example 的值相同（示例值已公开）：" + "、".join(hits_same)) if hits_same else "敏感变量都不同于示例值")

    # 4. env-example 里有、env 里没有的变量
    if example:
        missing = sorted(k for k in example if k not in env)
        unsuitable = [k for k in missing if k in UNSUITABLE_DEFAULTS]
        for k in unsuitable:
            if any(r[1] == k and r[0] == FAIL for r in res):
                continue
            add(HINT, k, "未配置（使用默认值）：" + UNSUITABLE_DEFAULTS[k])
        rest = [k for k in missing if k not in UNSUITABLE_DEFAULTS and not any(r[1] == k for r in res)]
        if rest:
            add(HINT, "未配置的其他变量", f"{len(rest)} 个使用默认值：" + "、".join(rest))
    return res


def report(res):
    for level, name, msg in res:
        print(f"[{level}] {name}：{msg}")
    fails = sum(1 for r in res if r[0] == FAIL)
    hints = sum(1 for r in res if r[0] == HINT)
    print(f"\n合计：通过 {sum(1 for r in res if r[0] == PASS)}，不通过 {fails}，提示 {hints}")
    return fails


GOOD = """
SPRING_PROFILES_ACTIVE=prod
SA_TOKEN_JWT_SECRET=k3Jd8sLq0Zp2VxN7mR4tYw9aBcE1fGhU5iOj6KlMnPq=
SOCIAL_STATE_SECRET=Zx9Qw3Er5Ty7Ui1Op2As4Df6Gh8Jk0Lz3Xc5Vb7Nm9Qq=
MYBATIS_ENCRYPT_PASSWORD=0123456789abcdef0123456789abcdef
GS_VISITOR_ID_HASH_KEY=fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210
DB_URL=jdbc:postgresql://db.internal:5432/mystery?reWriteBatchedInserts=true
DB_USERNAME=mystery_app
DB_PASSWORD=Xk29!sdfQw
REDIS_PASSWORD=Rd8!kwq92Lm
MONITOR_USERNAME=ops
MONITOR_PASSWORD=Mq72!lkaPo
APP_EXTERNAL_URL=https://gs.example.com
OSS_ENDPOINT=oss-cn-hangzhou.aliyuncs.com
OSS_ACCESS_KEY=LTAIexamplekeyid
OSS_SECRET_KEY=exampleSecretValue0987
OSS_BUCKET=gs-prod
GS_VISITOR_SMS_ENABLED=true
GS_VISITOR_SMS_TEMPLATE=SMS_123456
GS_STORAGE_MODE=s3
GS_AI_MODE=off
"""

BAD = """
SA_TOKEN_JWT_SECRET=short
SOCIAL_STATE_SECRET=change-me-please
MYBATIS_ENCRYPT_PASSWORD=tooshort
DB_USERNAME=sparkone
DB_PASSWORD=admin123
GS_VISITOR_SMS_ENABLED=false
GS_AI_MODE=mock
GS_SPEECH_MODE=mock
GS_STORAGE_MODE=local
GS_STORAGE_LOCAL_DIR=/Users/jin/.mystery/oss-local
GS_VISITOR_SMS_MOCK_CODE=123456
GS_JOB_ENABLED=false
OSS_SECRET_KEY=ruoyi123
APP_EXTERNAL_URL=http://localhost:80
"""

EXAMPLE = "GS_VISITOR_SMS_ENABLED=false\nMAIL_ENABLED=false\n# GS_VISITOR_ID_HASH_KEY=\nSSO_SYNC_ENABLED=false\nFOO_EXTRA=1\n"


def self_test():
    ex = example_keys(EXAMPLE)
    good = run_checks(parse_env(GOOD), ex)
    bad = run_checks(parse_env(BAD), ex)
    failed_good = [r[1] for r in good if r[0] == FAIL]
    failed_bad = {r[1] for r in bad if r[0] == FAIL}
    expected = {"DB_URL", "REDIS_PASSWORD", "SA_TOKEN_JWT_SECRET 长度", "SOCIAL_STATE_SECRET 长度", "MYBATIS_ENCRYPT_PASSWORD",
                "GS_VISITOR_ID_HASH_KEY", "GS_VISITOR_SMS_ENABLED", "GS_AI_MODE", "GS_SPEECH_MODE", "GS_STORAGE_MODE",
                "模拟配置", "GS_JOB_ENABLED", "默认凭证", "本机路径", "占位值", "APP_EXTERNAL_URL", "OSS_ENDPOINT"}
    errors = []
    if failed_good:
        errors.append(f"好样例不应有不通过项：{failed_good}")
    if not expected <= failed_bad:
        errors.append(f"坏样例缺少预期的不通过项：{sorted(expected - failed_bad)}")
    if any(r[1] == "MAIL_ENABLED" and r[0] == HINT for r in good) is False:
        errors.append("好样例应对未配置的 MAIL_ENABLED 给出提示")
    # 不得泄露值
    leaked = [r for r in bad if "admin123" in r[2] or "ruoyi123" in r[2] or "Xk29" in r[2]]
    if leaked:
        errors.append(f"输出里出现了变量值：{leaked}")
    if parse_env("export A='x y'\n# c\nB=\"1\"\nbad line\n") != {"A": "x y", "B": "1"}:
        errors.append("parse_env 解析结果不对")
    if errors:
        print("自测失败：\n  " + "\n  ".join(errors))
        return 1
    print(f"自测通过：好样例 0 项不通过；坏样例 {len(failed_bad)} 项不通过（含全部预期项）")
    return 0


def main():
    ap = argparse.ArgumentParser(description="生产环境变量静态检查")
    ap.add_argument("env_file", nargs="?", help="env 文件路径（KEY=VALUE）")
    ap.add_argument("--example", default=DEFAULT_EXAMPLE, help="env-example.properties 路径，默认取仓库内的")
    ap.add_argument("--self-test", action="store_true", help="用内置的好、坏样例验证判断逻辑")
    args = ap.parse_args()
    if args.self_test:
        sys.exit(self_test())
    if not args.env_file:
        ap.error("需要给出 env 文件路径，或使用 --self-test")
    with open(args.env_file, encoding="utf-8") as f:
        env = parse_env(f.read())
    example = None
    if os.path.isfile(args.example):
        with open(args.example, encoding="utf-8") as f:
            example = example_keys(f.read())
    else:
        print(f"[提示] 找不到 env-example：{args.example}，跳过“未配置变量”检查")
    print(f"检查文件：{args.env_file}（{len(env)} 个变量）\n")
    sys.exit(1 if report(run_checks(env, example)) else 0)


if __name__ == "__main__":
    main()
