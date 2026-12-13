# Tenant Branding + SSO — Release Notes

Branch: `feat/tenant-branding`
Tested HEAD: `d2909628ffab4da2e85ca665538b5179ab0c94e6` (plus Phase 12/13 docs)
Target release: SparkOne 5.5.0

## Summary

Introduces sub-domain driven multi-tenant branding and enterprise SSO
for SparkOne. Each tenant owns a `tenant_code` surfaced as
`admin-<code>.sparkone.com` / `<code>.sparkone.com`; Nginx injects
`X-Tenant-Code`, which the new `TenantCodeFilter` resolves into a
branding payload (logo, colour, login mode, SSO providers) consumed by
both admin (`web/`) and user (`user-ui/`) SPAs. Tenants can configure
DingTalk / WeCom / Feishu SSO per platform, trigger manual
account/department sync, and rely on the `tenantSsoSyncJob` SnailJob
executor for daily reconciliation. All authentication flows (password,
SSO authorization-code, platform silent login) share HMAC-signed state
to prevent cross-tenant token replay.

## Database migrations to run (in order)

SparkOne's canonical schema is PostgreSQL (`script/sql/postgres/**`)
with parity scripts maintained for MySQL, SQL Server and Oracle under
`script/sql/update/`. Both migration files below are written against
PostgreSQL syntax; copy/adapt to MySQL if that dialect is in use.

1. `docs/plans/2026-04-17-tenant-branding-migrations.sql`（原仓库路径；该脚本已并入 Flyway 基线，mystery 不再单独保留）
   - Adds columns to `sys_tenant` (`tenant_code`, `login_mode`, `logo`,
     `brand_primary_color`, `brand_name`, `ext_config`).
   - Creates `sys_tenant_sso_config`, `sys_tenant_sso_sync_log`.
   - Adds `sys_user.sso_source`, `sys_user.sso_ext`,
     `sys_dept.sso_source`, `sys_dept.sso_ext_id`.
   - Seeds default row for tenant `000000` (`tenant_code='root'`).

2. `docs/plans/2026-04-17-tenant-branding-permissions.sql`（原仓库路径；该脚本已并入 Flyway 基线，mystery 不再单独保留）
   - Inserts menu entries for `系统管理 -> 租户品牌 / SSO 配置`.
   - Grants the new permissions to the super-admin role.

Dialect note: if the deployment uses MySQL, replace `jsonb` with
`json`, `TEXT` with `longtext` where appropriate, and swap
`CREATE INDEX IF NOT EXISTS` for the MySQL-safe equivalent before
running.

## Required configuration

| Key                                        | Scope    | Required | Notes                                                                 |
|--------------------------------------------|----------|----------|-----------------------------------------------------------------------|
| `sparkone.social.state-secret`             | admin    | yes      | HMAC secret for `state` parameter in SSO authorize / callback.        |
| `sparkone.dev.default-tenant-code`         | admin    | dev only | Fallback tenant code when request host does not match the pattern.    |
| `VITE_DEV_TENANT_CODE`                     | web / user-ui | dev only | Lets Vite dev server bypass host parsing; defaults to `root`.  |

`sparkone.social.state-secret` MUST be rotated away from the default
before first production boot. The application will log a warning and
refuse SSO callbacks if the default value is detected.

## Required infra

- Wildcard DNS record covering `*.sparkone.com` (and optional
  `*.sparkone.local` for on-prem).
- Wildcard TLS certificate for the above (Let's Encrypt DNS-01 or
  commercial CA).
- Nginx with the rendered template from
  `deploy/nginx/tenant-wildcard.example.conf`; see the comments in
  that file for placeholder substitution.
- Redis (already required) — used for brand cache and SSO state nonce.
- ~~SnailJob server reachable by the admin process.~~ (Obsolete: SnailJob was removed; the directory sync is now a Spring `@Scheduled` job, off by default, see `SSO_SYNC_ENABLED` / `SSO_SYNC_CRON` in `env-example.properties`.)

## SnailJob console setup (obsolete)

1. Create executor `tenantSsoSyncJob`.
2. Cron: `0 0 2 * * ?` (daily 02:00 local).
3. Route policy: `consistent hash` (ensures the same tenant run stays
   on one node during retries).
4. Retry: 3 attempts, exponential backoff.
5. Alarm: failure threshold 1 (on-call should see partial-syncs).

## Backward compatibility

- `LoginBody.tenantId` is still accepted. When `X-Tenant-Code` is
  present on the request the filter reconciles both and emits a
  warning if they disagree; `tenantId` remains authoritative for
  legacy integrations.
- `AuthController.tenantList` is now restricted to the `root` tenant
  (i.e. only `admin-root.sparkone.com`) — reduces enumeration of other
  tenants. Users on a tenant sub-domain see only their own tenant in
  the dropdown.
- Password login flow untouched; existing bookmark URLs continue to
  work because the tenant is inferred from the host.

## Known limitations / TODOs

1. **Platform fetcher skeletons** — the initial implementations walk
   only the first page of each API:
   - DingTalk: single `user/list` + `department/list` call.
   - WeCom: flat `user/simplelist` call (no department recursion).
   - Feishu: first page of `contact/v3/users` only.
   Full traversal / cursor pagination is tracked as a follow-up.
2. **Silent-login JS-SDK calls** — the `dd.ready`, `wx.config`, and
   `h5sdk.ready` invocations are stubbed as `TODO` and need
   verification against each platform's real SDK behaviour inside the
   native client.
3. **SSO admin page tenant context** — the config editor reads
   `LoginHelper.getTenantId()`; switching tenants from inside a logged
   session still relies on the existing tenant-switch dropdown in the
   admin header.
4. **Avatar storage** — `SysUser.avatar` is a `Long` (OSS file id) so
   the synced platform avatar URL is persisted only on `SysSocial`,
   not on the user row itself. Downloading + re-uploading to OSS is
   out of scope for this release.
6. **Unrelated build failure** — the pre-existing `web/src/views/ruoyi-surge/*`
   module references API helpers that do not exist on `main` either.
   This is not introduced by, nor fixed by, this branch.

## Tested compile

- `mvn -pl sparkone-admin -am compile -DskipTests` — SUCCESS as of
  commit `d2909628ffab4da2e85ca665538b5179ab0c94e6`.

## Test coverage

New automated tests added with this work:

- Backend
  - `sparkone-admin/src/test/java/org/dromara/web/service/TenantBrandServiceTest.java`
  - `sparkone-modules/sparkone-system/src/test/java/org/dromara/system/service/impl/TenantSsoConfigServiceTest.java`
  - `sparkone-admin/src/test/java/org/dromara/web/util/SocialAuthStateHolderTest.java`
- Frontend
  - `web/src/utils/__tests__/tenant.spec.ts`

Manual verification flow lives in
`docs/plans/2026-04-17-tenant-branding-e2e-checklist.md` and MUST be
run on a staging tenant before GA sign-off.
