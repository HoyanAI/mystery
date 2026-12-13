# Tenant Branding + SSO — End-to-End Verification Checklist

Use this list to sign off on the `feat/tenant-branding` release after
the artefacts are deployed to a staging environment. Each box maps to
a single observable behaviour; tick only once the described result is
verified with screenshots, logs, or DB rows.

Reference plan: `docs/plans/2026-04-17-multi-tenant-domain-branding-sso-plan.md`
Reference design: `docs/plans/2026-04-17-multi-tenant-domain-branding-sso-design.md`

## Prerequisites
- [ ] Database migrations applied (已并入 Flyway 基线 V1/V2；原脚本 `2026-04-17-tenant-branding-migrations.sql` 不再单独保留)
- [ ] Permission menu rows added (已并入 Flyway 基线 V1/V2；原脚本 `2026-04-17-tenant-branding-permissions.sql` 不再单独保留)
- [ ] `sparkone.social.state-secret` set in application config (NOT default)
- [ ] Redis reachable
- [ ] Nginx reloaded with new config; wildcard SSL valid

## Local dev (lvh.me)
- [ ] `admin-root.lvh.me:5173` loads the login page
- [ ] DevTools network: `/dev-api/tenant/brand` request includes `X-Tenant-Code: root`, response 200 with brand JSON
- [ ] Password login admin/admin123 succeeds -> routed to `/index` -> `root/dashboard.vue` renders KPIs

## Tenant onboarding
- [ ] Create tenant `acme` in admin UI with `tenant_code=acme`
- [ ] Visit `admin-acme.lvh.me:5173`; login page shows; brand fetched ok
- [ ] Add `views/tenant/acme/login.vue` (copy of root + color tweak); rebuild; verify acme-specific render

## SSO config
- [ ] Open `/system/tenant/sso?tenantId=<acme-id>`; fill DingTalk (test) credentials, save
- [ ] Brand response now includes `dingtalk` in `ssoPlatforms`
- [ ] Login page shows DingTalk button; clicking navigates to dingtalk authorize URL (state present)

## Account sync
- [ ] Click `[立即同步]` for dingtalk -> polling shows status=SUCCESS or PARTIAL
- [ ] `sys_user` table has new rows with `tenant_code_<mobile>` user_name
- [ ] `sys_dept` has rows with `sso_source='dingtalk'`
- [ ] `sys_tenant_sso_sync_log` has the run logged

## SSO login
- [ ] Open dingtalk app, scan callback URL -> returns to `/sso-callback?code=&state=`
- [ ] Server validates HMAC state, finds bound user -> token issued, lands on dashboard
- [ ] An unbound dingtalk account (not synced) -> server responds "未授权访问"

## Cross-tenant safety
- [ ] Logged in to `admin-acme`, manually visit `admin-bluesky.lvh.me/index` -> 401 (token tenant mismatch)
- [ ] Without token, request `/api/tenant/brand` from a fake `admin-xyz.lvh.me` -> 404 from filter

## Cache invalidation
- [ ] Update tenant brand_name; refresh login page within 30s -> new brand shows (cache evicted)

## Periodic sync
- [ ] Enable the Spring scheduled sync (`SSO_SYNC_ENABLED=true`, `SSO_SYNC_CRON`, default `0 0 2 * * ?`; SnailJob was removed)
- [ ] Wait for the scheduled run (or trigger the manual sync) -> log row appears with the matching `trigger_type`
