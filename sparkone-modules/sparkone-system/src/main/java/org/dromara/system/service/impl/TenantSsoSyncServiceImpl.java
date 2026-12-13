package org.dromara.system.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.constant.CacheNames;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.SpringUtils;
import org.dromara.common.mybatis.helper.DataPermissionHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.system.domain.SysDept;
import org.dromara.system.domain.SysSocial;
import org.dromara.system.domain.SysUser;
import org.dromara.system.domain.SysTenantSsoSyncLog;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.domain.vo.SysTenantVo;
import org.dromara.system.mapper.SysDeptMapper;
import org.dromara.system.mapper.SysSocialMapper;
import org.dromara.system.mapper.SysTenantSsoSyncLogMapper;
import org.dromara.system.mapper.SysUserMapper;
import org.dromara.system.service.ISysTenantService;
import org.dromara.system.service.ITenantSsoConfigService;
import org.dromara.system.service.ITenantSsoSyncService;
import org.dromara.system.sso.dto.PlatformDept;
import org.dromara.system.sso.dto.PlatformUser;
import org.dromara.system.sso.fetcher.PlatformUserFetcher;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 租户 SSO 通讯录同步服务实现。
 *
 * <p>流程：</p>
 * <ol>
 *   <li>Redisson 分布式锁 sso:sync:{tenantId}:{platform}</li>
 *   <li>若 is_dept_master=true 则同步该平台部门树（企微保留 ID 增量更新，其他平台重建）</li>
 *   <li>按社交绑定 / mobile / user_name 匹配用户，upsert sys_user + sys_social 绑定</li>
 *   <li>同步员工资料并停用离职员工，只操作用户和社交绑定，不覆盖角色关联</li>
 *   <li>无论成败写一条 sys_tenant_sso_sync_log</li>
 * </ol>
 *
 * @author SparkOne
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TenantSsoSyncServiceImpl implements ITenantSsoSyncService {

    /** sys_user / sys_social 中 user_name / nick_name 列宽（DDL 已扩到 64） */
    private static final int NAME_MAX = 64;

    /** 企业微信平台标识，用于兼容未返回手机号时的员工匹配。 */
    private static final String PLATFORM_WECOM = "wecom";

    private final ITenantSsoConfigService configService;
    private final SysTenantSsoSyncLogMapper syncLogMapper;
    private final SysDeptMapper deptMapper;
    private final SysUserMapper userMapper;
    private final SysSocialMapper socialMapper;
    private final ISysTenantService tenantService;
    private final RedissonClient redissonClient;
    private final List<PlatformUserFetcher> fetcherList;

    private Map<String, PlatformUserFetcher> fetchersByPlatform;

    @PostConstruct
    void init() {
        this.fetchersByPlatform = fetcherList.stream()
            .collect(Collectors.toMap(PlatformUserFetcher::platform, f -> f));
        log.info("TenantSsoSyncService 已注册平台适配: {}", fetchersByPlatform.keySet());
    }

    @Override
    public SysTenantSsoSyncLog sync(String tenantId, String platform, String triggerType) {
        if (StrUtil.isBlank(tenantId) || StrUtil.isBlank(platform)) {
            throw new ServiceException("tenantId / platform 不能为空");
        }

        RLock lock = redissonClient.getLock("sso:sync:" + tenantId + ":" + platform);
        boolean acquired = false;
        long t0 = System.currentTimeMillis();
        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();
        syncLog.setTenantId(tenantId);
        syncLog.setPlatform(platform);
        syncLog.setTriggerType(triggerType);
        syncLog.setCreateTime(new Date());
        syncLog.setTotalCount(0);
        syncLog.setCreatedCount(0);
        syncLog.setUpdatedCount(0);
        syncLog.setFailedCount(0);

        // 后台同步运行在 ForkJoinPool 异步线程，没有 Sa-Token 上下文；
        // SysUserMapper.update / updateById 等带 @DataPermission 注解的方法会触碰 SaHolder 抛错，
        // 整段同步统一忽略数据权限拦截。
        DataPermissionHelper.enableIgnore();
        try {
            acquired = lock.tryLock(0, 30, TimeUnit.MINUTES);
            if (!acquired) {
                throw new ServiceException("同步进行中，请稍后再试");
            }

            SysTenantSsoConfigVo cfg = configService.getByTenantAndPlatform(tenantId, platform);
            if (cfg == null) {
                throw new ServiceException("未配置 " + platform + " 的 SSO 凭证");
            }
            PlatformUserFetcher fetcher = fetchersByPlatform.get(platform);
            if (fetcher == null) {
                throw new ServiceException("未找到平台适配: " + platform);
            }

            Map<String, Long> deptIdMap = Boolean.TRUE.equals(cfg.getIsDeptMaster())
                ? syncDepts(cfg, platform, fetcher)
                : Map.of();

            syncUsers(cfg, tenantId, platform, fetcher, deptIdMap, syncLog);

            syncLog.setStatus(syncLog.getFailedCount() != null && syncLog.getFailedCount() > 0
                ? "PARTIAL" : "SUCCESS");
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            syncLog.setStatus("FAILED");
            syncLog.setErrorMessage("同步线程被中断");
            log.error("sync interrupted tenant={} platform={}", tenantId, platform, ie);
        } catch (Exception e) {
            syncLog.setStatus("FAILED");
            syncLog.setErrorMessage(truncate(e.getMessage()));
            log.error("sync failed tenant={} platform={}", tenantId, platform, e);
        } finally {
            DataPermissionHelper.disableIgnore();
            syncLog.setCostMs(System.currentTimeMillis() - t0);
            try {
                TenantHelper.ignore(() -> syncLogMapper.insert(syncLog));
            } catch (Exception ex) {
                log.warn("写入 sso_sync_log 失败 tenant={} platform={}", tenantId, platform, ex);
            }
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
        return syncLog;
    }

    /**
     * 同步该平台下的部门树。企微保留已有部门 ID，更新部门资料并停用远端已缺失部门；
     * 避免原员工的 dept_id 和角色部门数据范围指向被物理删除的部门。
     * 其他平台继续删除 tenant+platform 维度的旧行后重建。
     *
     * @return externalId → dept_id 映射
     */
    @Transactional(rollbackFor = Exception.class)
    protected Map<String, Long> syncDepts(SysTenantSsoConfigVo cfg, String platform, PlatformUserFetcher fetcher) {
        List<PlatformDept> remote = fetcher.fetchDepts(cfg);
        String tenantId = cfg.getTenantId();
        Map<String, Long> idMap = new HashMap<>();
        TenantHelper.dynamic(tenantId, () -> {
            Map<String, SysDept> existingByExternalId = new HashMap<>();
            if (PLATFORM_WECOM.equalsIgnoreCase(platform)) {
                List<SysDept> existingDepts = deptMapper.selectList(Wrappers.<SysDept>lambdaQuery()
                    .eq(SysDept::getTenantId, tenantId)
                    .eq(SysDept::getSsoSource, platform));
                for (SysDept existingDept : existingDepts) {
                    if (StrUtil.isNotBlank(existingDept.getSsoExternalId())) {
                        idMap.put(existingDept.getSsoExternalId(), existingDept.getDeptId());
                        existingByExternalId.put(existingDept.getSsoExternalId(), existingDept);
                    }
                }
            } else {
                deptMapper.delete(Wrappers.<SysDept>lambdaQuery()
                    .eq(SysDept::getTenantId, tenantId)
                    .eq(SysDept::getSsoSource, platform));
            }
            if (CollUtil.isEmpty(remote)) {
                return;
            }
            Set<String> remoteExternalIds = remote.stream()
                .map(PlatformDept::externalId)
                .collect(Collectors.toSet());
            for (PlatformDept d : topologicalSort(remote)) {
                Long parentId = StrUtil.isNotBlank(d.parentExternalId())
                    && remoteExternalIds.contains(d.parentExternalId())
                    ? idMap.getOrDefault(d.parentExternalId(), 0L)
                    : 0L;
                String ancestors = parentId == 0L ? "0" : buildAncestors(parentId);
                SysDept existingDept = existingByExternalId.get(d.externalId());
                if (existingDept != null) {
                    if (!Objects.equals(existingDept.getParentId(), parentId)
                        || !Objects.equals(existingDept.getDeptName(), d.name())
                        || !Objects.equals(existingDept.getOrderNum(), d.order())
                        || !Objects.equals(existingDept.getAncestors(), ancestors)
                        || !"0".equals(existingDept.getStatus())) {
                        SysDept update = new SysDept();
                        update.setDeptId(existingDept.getDeptId());
                        update.setParentId(parentId);
                        update.setDeptName(d.name());
                        update.setOrderNum(d.order());
                        update.setAncestors(ancestors);
                        update.setStatus("0");
                        deptMapper.updateById(update);
                        existingDept.setParentId(parentId);
                        existingDept.setDeptName(d.name());
                        existingDept.setOrderNum(d.order());
                        existingDept.setAncestors(ancestors);
                        existingDept.setStatus("0");
                    }
                    continue;
                }
                SysDept dept = new SysDept();
                dept.setTenantId(tenantId);
                dept.setSsoSource(platform);
                dept.setSsoExternalId(d.externalId());
                dept.setParentId(parentId);
                dept.setDeptName(d.name());
                dept.setOrderNum(d.order());
                dept.setStatus("0");
                dept.setDelFlag("0");
                dept.setAncestors(ancestors);
                deptMapper.insert(dept);
                idMap.put(d.externalId(), dept.getDeptId());
            }
            if (PLATFORM_WECOM.equalsIgnoreCase(platform)) {
                for (Map.Entry<String, SysDept> entry : existingByExternalId.entrySet()) {
                    if (!remoteExternalIds.contains(entry.getKey())) {
                        SysDept missing = new SysDept();
                        missing.setDeptId(entry.getValue().getDeptId());
                        missing.setStatus("1");
                        deptMapper.updateById(missing);
                        idMap.remove(entry.getKey());
                    }
                }
            }
        });
        clearDeptCaches();
        return idMap;
    }

    /**
     * 同步用户及 sys_social 绑定。
     *
     * <p>员工资料按平台通讯录正常新增、更新；本次未返回的员工仅停用账号。
     * 全程不写入或删除 sys_user_role，因此已有角色关联不会因平台未返回角色而被清空。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    protected void syncUsers(SysTenantSsoConfigVo cfg, String tenantId, String platform,
                             PlatformUserFetcher fetcher, Map<String, Long> deptIdMap,
                             SysTenantSsoSyncLog syncLog) {
        List<PlatformUser> remote = fetcher.fetchUsers(cfg);
        syncLog.setTotalCount(remote.size());
        if (CollUtil.isEmpty(remote)) {
            return;
        }

        SysTenantVo tenant = TenantHelper.ignore(() -> tenantService.queryByTenantId(tenantId));
        String tenantCode = tenant != null && StrUtil.isNotBlank(tenant.getTenantCode())
            ? tenant.getTenantCode() : tenantId;

        Set<Long> seenUserIds = new HashSet<>();
        Set<Long> claimedUserIds = new HashSet<>();
        int created = 0, updated = 0, failed = 0;
        boolean isWecom = PLATFORM_WECOM.equalsIgnoreCase(platform);

        // 不用 setDynamic + clearDynamic：后者会清掉员工切换租户时的请求级动态租户
        String previousTenant = TenantHelper.pushDynamic(tenantId);
        try {
            for (PlatformUser u : remote) {
                try {
                    if (StrUtil.isBlank(u.externalId())) {
                        failed++;
                        continue;
                    }
                    Long deptId = deptIdMap.getOrDefault(u.deptExternalId(), 0L);
                    String mobile = normalizeMobile(u.mobile());

                    // 1) 优先按 sys_social(source, open_id) 找已绑定用户
                    SysUser existing = null;
                    boolean forceNewUser = false;
                    String authId = platform + "_" + u.externalId();
                    SysSocial binding = socialMapper.selectOne(new LambdaQueryWrapper<SysSocial>()
                        .eq(SysSocial::getTenantId, tenantId)
                        .eq(SysSocial::getSource, platform)
                        .and(w -> w.eq(SysSocial::getOpenId, u.externalId()).or().eq(SysSocial::getAuthId, authId))
                        .last("LIMIT 1"));
                    if (binding != null) {
                        existing = userMapper.selectById(binding.getUserId());
                        if (existing != null && claimedUserIds.contains(existing.getUserId())) {
                            log.warn("检测到同平台多个外部账号绑定同一用户，将为当前账号拆分新用户"
                                + " tenant={} platform={} userId={}", tenantId, platform, existing.getUserId());
                            existing = null;
                            forceNewUser = true;
                        }
                    }
                    // 2) 兜底：mobile 不空时按手机号查（兼容老数据 / 未来手工建账号）
                    if (existing == null && !forceNewUser && StrUtil.isNotBlank(mobile)) {
                        List<SysUser> mobileUsers = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .eq(SysUser::getTenantId, tenantId)
                            .eq(SysUser::getPhonenumber, mobile));
                        List<SysUser> eligibleMobileUsers = filterEligibleFallbackUsers(
                            mobileUsers, tenantId, platform, claimedUserIds);
                        if (eligibleMobileUsers.size() == 1) {
                            existing = eligibleMobileUsers.get(0);
                        } else if (eligibleMobileUsers.size() > 1) {
                            log.warn("手机号在本地对应多个可候选用户，将新建不带手机号的独立账号"
                                + " tenant={} platform={} count={}", tenantId, platform, eligibleMobileUsers.size());
                        }
                    }
                    // 新建账号只有在手机号可安全入库时才沿用手机号用户名，避免跳过重复手机号后仍撞 user_name。
                    boolean mobileAvailableForNewUser = existing == null
                        && isMobileAvailable(tenantId, mobile, null);
                    // 用户名对同一 userid 是确定性的，同时用于查找（孤儿恢复）和插入
                    String username = buildUsername(tenantCode, platform, u,
                        mobileAvailableForNewUser ? mobile : null);
                    // 3) 孤儿恢复：按 (tenant_id, user_name) 兜底
                    //    买单早期同步因 access_token / 列宽等异常留下的"有 sys_user 无 sys_social"脏数据；
                    //    后续 upsertSocial 会自动补上绑定，下次同步走第 1 层即可命中。
                    if (existing == null && !forceNewUser) {
                        List<SysUser> usernameUsers = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .eq(SysUser::getTenantId, tenantId)
                            .eq(SysUser::getUserName, username));
                        List<SysUser> eligibleUsernameUsers = filterEligibleFallbackUsers(
                            usernameUsers, tenantId, platform, claimedUserIds);
                        if (eligibleUsernameUsers.size() == 1) {
                            existing = eligibleUsernameUsers.get(0);
                        }
                    }
                    // 4) 企微新应用可能不返回 mobile：姓名在本租户唯一时，
                    //    复用原员工记录并补充 social 绑定，避免创建无角色的重复账号。
                    if (existing == null && !forceNewUser && isWecom && StrUtil.isNotBlank(u.name())) {
                        List<SysUser> sameNameUsers = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .eq(SysUser::getTenantId, tenantId)
                            .eq(SysUser::getNickName, u.name()));
                        List<SysUser> eligibleSameNameUsers = filterEligibleFallbackUsers(
                            sameNameUsers, tenantId, platform, claimedUserIds);
                        if (eligibleSameNameUsers.size() == 1) {
                            existing = eligibleSameNameUsers.get(0);
                        }
                    }

                    Long userId;
                    if (existing == null) {
                        SysUser nu = new SysUser();
                        nu.setTenantId(tenantId);
                        nu.setUserName(username);
                        nu.setNickName(clip(StrUtil.isNotBlank(u.name()) ? u.name() : u.externalId(), NAME_MAX));
                        nu.setPhonenumber(mobileAvailableForNewUser ? StrUtil.nullToEmpty(mobile) : "");
                        nu.setDeptId(deptId == 0L ? null : deptId);
                        nu.setStatus("0");
                        nu.setUserType("sys_user");
                        // 不可登密码：随机 UUID 哈希
                        nu.setPassword(BCrypt.hashpw(UUID.randomUUID().toString()));
                        userMapper.insert(nu);
                        userId = nu.getUserId();
                        claimedUserIds.add(userId);
                        created++;
                    } else {
                        claimedUserIds.add(existing.getUserId());
                        SysUser upd = new SysUser();
                        upd.setUserId(existing.getUserId());
                        boolean hasChanges = false;
                        if (StrUtil.isNotBlank(u.name())) {
                            upd.setNickName(clip(u.name(), NAME_MAX));
                            hasChanges = true;
                        }
                        if (deptId != 0L) {
                            upd.setDeptId(deptId);
                            hasChanges = true;
                        }
                        if (StrUtil.isNotBlank(mobile) && isMobileAvailable(tenantId, mobile, existing.getUserId())) {
                            upd.setPhonenumber(mobile);
                            hasChanges = true;
                        }
                        // status=1 无法区分同步离职与管理员手工停用，不自动恢复。
                        if (hasChanges) {
                            userMapper.updateById(upd);
                            updated++;
                        }
                        userId = existing.getUserId();
                    }
                    seenUserIds.add(userId);

                    upsertSocial(tenantId, userId, platform, u);
                } catch (Exception ex) {
                    failed++;
                    log.warn("同步单个用户失败 userid={} platform={}: {}",
                        u.externalId(), platform, ex.getMessage());
                }
            }

            // 标记离职：本租户+本平台已有 social 绑定 + 本次未出现。
            // 仅修改 sys_user.status，不删除员工资料及 sys_user_role 角色关联。
            disableMissingUsers(tenantId, platform, seenUserIds);
        } finally {
            TenantHelper.restoreDynamic(previousTenant);
        }

        syncLog.setCreatedCount(created);
        syncLog.setUpdatedCount(updated);
        syncLog.setFailedCount(failed);
    }

    private void upsertSocial(String tenantId, Long userId, String platform, PlatformUser u) {
        String authId = platform + "_" + u.externalId();
        List<SysSocial> existingList = socialMapper.selectList(new LambdaQueryWrapper<SysSocial>()
            .eq(SysSocial::getTenantId, tenantId)
            .eq(SysSocial::getSource, platform)
            .and(w -> w.eq(SysSocial::getOpenId, u.externalId()).or().eq(SysSocial::getAuthId, authId)));
        if (CollUtil.isEmpty(existingList)) {
            SysSocial social = new SysSocial();
            social.setTenantId(tenantId);
            fillSocialBinding(social, userId, platform, u, authId);
            // sys_social.access_token NOT NULL，同步无登录令牌时落空串占位（与 SocialLoginController 一致）
            social.setAccessToken("");
            socialMapper.insert(social);
        } else {
            for (SysSocial existing : existingList) {
                fillSocialBinding(existing, userId, platform, u, authId);
                if (existing.getAccessToken() == null) {
                    existing.setAccessToken("");
                }
                socialMapper.updateById(existing);
            }
        }
    }

    private void fillSocialBinding(SysSocial social, Long userId, String platform, PlatformUser u, String authId) {
        social.setUserId(userId);
        social.setSource(platform);
        social.setOpenId(u.externalId());
        social.setAuthId(authId);
        social.setUnionId(u.unionId());
        social.setUserName(clip(StrUtil.isNotBlank(u.name()) ? u.name() : u.externalId(), NAME_MAX));
        social.setNickName(clip(u.name(), NAME_MAX));
        social.setAvatar(u.avatar());
    }

    private void disableMissingUsers(String tenantId, String platform, Set<Long> seenUserIds) {
        List<SysSocial> bindings = socialMapper.selectList(new LambdaQueryWrapper<SysSocial>()
            .eq(SysSocial::getTenantId, tenantId)
            .eq(SysSocial::getSource, platform));
        if (CollUtil.isEmpty(bindings)) {
            return;
        }
        Set<Long> toDisable = new HashSet<>();
        for (SysSocial s : bindings) {
            if (!seenUserIds.contains(s.getUserId())) {
                toDisable.add(s.getUserId());
            }
        }
        if (toDisable.isEmpty()) {
            return;
        }
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
            .eq(SysUser::getTenantId, tenantId)
            .in(SysUser::getUserId, toDisable)
            .set(SysUser::getStatus, "1"));
        log.info("标记离职用户 tenant={} platform={} count={}", tenantId, platform, toDisable.size());
    }

    /**
     * 拓扑排序：父优先。外部 ID 不在集合中的父节点当作根处理。
     */
    private List<PlatformDept> topologicalSort(List<PlatformDept> raw) {
        Map<String, PlatformDept> byId = new HashMap<>();
        for (PlatformDept d : raw) {
            byId.put(d.externalId(), d);
        }
        List<PlatformDept> ordered = new ArrayList<>(raw.size());
        Set<String> visited = new HashSet<>();
        Deque<PlatformDept> stack = new ArrayDeque<>();
        for (PlatformDept d : raw) {
            if (visited.contains(d.externalId())) {
                continue;
            }
            stack.clear();
            PlatformDept cur = d;
            while (cur != null && !visited.contains(cur.externalId())) {
                stack.push(cur);
                cur = StrUtil.isBlank(cur.parentExternalId()) ? null : byId.get(cur.parentExternalId());
            }
            while (!stack.isEmpty()) {
                PlatformDept node = stack.pop();
                if (visited.add(node.externalId())) {
                    ordered.add(node);
                }
            }
        }
        return ordered;
    }

    private String buildAncestors(Long parentId) {
        SysDept parent = deptMapper.selectById(parentId);
        if (parent == null || parent.getAncestors() == null) {
            return "0," + parentId;
        }
        return parent.getAncestors() + "," + parentId;
    }

    private String truncate(String msg) {
        if (msg == null) {
            return null;
        }
        return msg.length() > 500 ? msg.substring(0, 500) : msg;
    }

    /**
     * 用户名生成：mobile 优先（沿用老规则），无 mobile 时回落到 平台前缀 + userid。
     * 全量场景下保证唯一：tenantCode 作为命名空间，mobile/userid 在租户内唯一。
     *
     * <p>超过 {@link #NAME_MAX} 字符时（极端情况：长 tenantCode + 64-byte WeCom userid）
     * 降级到 {@code tenantCode_w_<md5(userid)[0:8]>}，仍保持同 userid 幂等。</p>
     */
    private String buildUsername(String tenantCode, String platform, PlatformUser u, String mobile) {
        String candidate = StrUtil.isNotBlank(mobile)
            ? tenantCode + "_" + mobile
            : tenantCode + "_" + platform + "_" + u.externalId();
        if (candidate.length() <= NAME_MAX) {
            return candidate;
        }
        // 兜底：用 MD5 短哈希压缩；tenantCode 也截断防御过长
        String shortTenant = tenantCode.length() > 50 ? tenantCode.substring(0, 50) : tenantCode;
        String shortHash = SecureUtil.md5(u.externalId()).substring(0, 8);
        return shortTenant + "_w_" + shortHash;
    }

    private static String clip(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    private List<SysUser> filterEligibleFallbackUsers(List<SysUser> users, String tenantId, String platform,
                                                      Set<Long> claimedUserIds) {
        if (CollUtil.isEmpty(users)) {
            return List.of();
        }
        List<SysUser> eligible = new ArrayList<>();
        for (SysUser user : users) {
            if (user.getUserId() == null || claimedUserIds.contains(user.getUserId())) {
                continue;
            }
            boolean alreadyBound = socialMapper.exists(new LambdaQueryWrapper<SysSocial>()
                .eq(SysSocial::getTenantId, tenantId)
                .eq(SysSocial::getSource, platform)
                .eq(SysSocial::getUserId, user.getUserId()));
            if (!alreadyBound) {
                eligible.add(user);
            }
        }
        return eligible;
    }

    private boolean isMobileAvailable(String tenantId, String mobile, Long userId) {
        if (StrUtil.isBlank(mobile)) {
            return true;
        }
        boolean exists = userMapper.exists(new LambdaQueryWrapper<SysUser>()
            .eq(SysUser::getTenantId, tenantId)
            .eq(SysUser::getPhonenumber, mobile)
            .ne(userId != null, SysUser::getUserId, userId));
        if (exists) {
            log.warn("跳过重复手机号回写 tenant={} userId={}", tenantId, userId);
        }
        return !exists;
    }

    private String normalizeMobile(String mobile) {
        if (StrUtil.isBlank(mobile)) {
            return null;
        }
        String normalized = mobile.trim().replace(" ", "").replace("-", "");
        if (normalized.startsWith("+86")) {
            normalized = normalized.substring(3);
        } else if (normalized.startsWith("0086")) {
            normalized = normalized.substring(4);
        } else if (normalized.startsWith("86") && normalized.length() == 13) {
            normalized = normalized.substring(2);
        }
        if (!normalized.matches("\\d{11}")) {
            log.warn("忽略格式不正确或超出 11 位的平台手机号");
            return null;
        }
        return normalized;
    }

    private void clearDeptCaches() {
        try {
            CacheManager cacheManager = SpringUtils.getBean(CacheManager.class);
            clearCache(cacheManager, CacheNames.SYS_DEPT);
            clearCache(cacheManager, CacheNames.SYS_DEPT_AND_CHILD);
        } catch (Exception ex) {
            log.debug("清理部门缓存失败: {}", ex.getMessage());
        }
    }

    private void clearCache(CacheManager cacheManager, String cacheName) {
        Cache cache = cacheManager.getCache(cacheName);
        if (cache != null) {
            cache.clear();
        }
    }
}
