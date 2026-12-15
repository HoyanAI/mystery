package org.dromara.gs.customer.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.constant.SystemConstants;
import org.dromara.common.core.enums.UserType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.customer.domain.GsCustomerProfile;
import org.dromara.gs.customer.domain.GsCustomerStore;
import org.dromara.gs.customer.domain.bo.GsCustomerAuthBo;
import org.dromara.gs.customer.domain.bo.GsCustomerBo;
import org.dromara.gs.customer.domain.vo.GsCustomerStoreOptionVo;
import org.dromara.gs.customer.domain.vo.GsCustomerVo;
import org.dromara.gs.customer.mapper.GsCustomerProfileMapper;
import org.dromara.gs.customer.mapper.GsCustomerStoreMapper;
import org.dromara.gs.customer.service.IGsCustomerService;
import org.dromara.gs.customer.util.GsCustomerSessionUtil;
import org.dromara.gs.store.domain.GsStore;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.mapper.GsStoreMapper;
import org.dromara.system.domain.SysRole;
import org.dromara.system.domain.SysUser;
import org.dromara.system.domain.SysUserRole;
import org.dromara.system.domain.bo.SysRoleBo;
import org.dromara.system.domain.bo.SysUserBo;
import org.dromara.system.mapper.SysRoleMapper;
import org.dromara.system.mapper.SysUserMapper;
import org.dromara.system.mapper.SysUserRoleMapper;
import org.dromara.system.service.ISysRoleService;
import org.dromara.system.service.ISysTenantService;
import org.dromara.system.service.ISysUserService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 客户账号服务。建账号、改状态、重置密码都走系统模块的服务，不直接写 sys_* 表；
 * 本服务只写 gs_customer_profile、gs_customer_store，租户条件由框架自动加。
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsCustomerServiceImpl implements IGsCustomerService {

    /** 客户角色的菜单：客户门户目录与按钮 */
    private static final Long[] CUSTOMER_ROLE_MENU_IDS = {26000L, 26001L, 26020L, 26021L, 26022L, 26040L, 26041L, 26060L, 26061L, 26062L};

    private final ISysUserService userService;
    private final ISysRoleService roleService;
    private final ISysTenantService tenantService;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final GsCustomerProfileMapper profileMapper;
    private final GsCustomerStoreMapper customerStoreMapper;
    private final GsStoreMapper storeMapper;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public TableDataInfo<GsCustomerVo> selectPage(GsCustomerBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        Long roleId = findCustomerRoleId();
        if (roleId == null) {
            return TableDataInfo.build();
        }
        // roleId 是 Long，拼进子查询没有注入风险；sys_user_role 不带租户，角色本身已按租户过滤
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
            .inSql(SysUser::getUserId, "select user_id from sys_user_role where role_id = " + roleId)
            .like(StrUtil.isNotBlank(bo.getUserName()), SysUser::getUserName, bo.getUserName())
            .like(StrUtil.isNotBlank(bo.getNickName()), SysUser::getNickName, bo.getNickName())
            .like(StrUtil.isNotBlank(bo.getPhonenumber()), SysUser::getPhonenumber, bo.getPhonenumber())
            .eq(StrUtil.isNotBlank(bo.getStatus()), SysUser::getStatus, bo.getStatus())
            .orderByDesc(SysUser::getCreateTime);
        Page<SysUser> page = userMapper.selectPage(pageQuery.build(), wrapper);
        List<Long> userIds = page.getRecords().stream().map(SysUser::getUserId).toList();
        Map<Long, GsCustomerProfile> profiles = new HashMap<>();
        Map<Long, Long> counts = new HashMap<>();
        if (!userIds.isEmpty()) {
            profileMapper.selectByIds(userIds).forEach(p -> profiles.put(p.getUserId(), p));
            List<Map<String, Object>> rows = customerStoreMapper.selectMaps(new QueryWrapper<GsCustomerStore>()
                .select("user_id", "count(*) as cnt").in("user_id", userIds).groupBy("user_id"));
            for (Map<String, Object> row : rows) {
                counts.put(((Number) row.get("user_id")).longValue(), ((Number) row.get("cnt")).longValue());
            }
        }
        List<GsCustomerVo> list = new ArrayList<>();
        for (SysUser user : page.getRecords()) {
            GsCustomerVo vo = toVo(user, profiles.get(user.getUserId()));
            vo.setStoreCount(counts.getOrDefault(user.getUserId(), 0L));
            list.add(vo);
        }
        return new TableDataInfo<>(list, page.getTotal());
    }

    @Override
    public GsCustomerVo selectById(Long userId) {
        GsTenantGuard.requireBrandTenant();
        SysUser user = requireCustomer(userId);
        GsCustomerVo vo = toVo(user, profileMapper.selectById(userId));
        List<Long> storeIds = findStoreIds(userId);
        vo.setStoreIds(storeIds);
        vo.setStoreCount((long) storeIds.size());
        return vo;
    }

    @Override
    public List<Long> selectStoreIds(Long userId) {
        GsTenantGuard.requireBrandTenant();
        requireCustomer(userId);
        return findStoreIds(userId);
    }

    private List<Long> findStoreIds(Long userId) {
        return customerStoreMapper.selectList(new LambdaQueryWrapper<GsCustomerStore>()
                .select(GsCustomerStore::getStoreId).eq(GsCustomerStore::getUserId, userId))
            .stream().map(GsCustomerStore::getStoreId).toList();
    }

    @Override
    public TableDataInfo<GsCustomerStoreOptionVo> selectStoreOptions(GsStoreBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        LambdaQueryWrapper<GsStore> wrapper = new LambdaQueryWrapper<GsStore>()
            .select(GsStore::getStoreId, GsStore::getStoreCode, GsStore::getStoreName,
                GsStore::getCity, GsStore::getRegion, GsStore::getSubRegion)
            .eq(GsStore::getStatus, SystemConstants.NORMAL)
            .like(StrUtil.isNotBlank(bo.getStoreCode()), GsStore::getStoreCode, bo.getStoreCode())
            .like(StrUtil.isNotBlank(bo.getStoreName()), GsStore::getStoreName, bo.getStoreName())
            .eq(StrUtil.isNotBlank(bo.getCity()), GsStore::getCity, bo.getCity())
            .orderByDesc(GsStore::getCreateTime).orderByAsc(GsStore::getStoreId);
        Page<GsCustomerStoreOptionVo> page = storeMapper.selectVoPage(pageQuery.build(), wrapper, GsCustomerStoreOptionVo.class);
        return TableDataInfo.build(page);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(GsCustomerBo bo) {
        String tenantId = GsTenantGuard.requireBrandTenant();
        // 先拿租户级锁再做唯一性和名额检查，避免并发新增时检查和插入之间被插队
        lockTenant(tenantId);
        SysUserBo user = new SysUserBo();
        user.setUserName(bo.getUserName().trim());
        user.setNickName(bo.getNickName().trim());
        user.setPhonenumber(bo.getPhonenumber());
        user.setEmail(bo.getEmail());
        checkUserUnique(user);
        if (!tenantService.checkAccountBalance(tenantId)) {
            throw new ServiceException("当前租户下用户名额不足，请联系管理员");
        }
        Long roleId = ensureCustomerRole(tenantId);
        user.setUserType(UserType.SYS_USER.getUserType());
        user.setStatus(SystemConstants.NORMAL);
        user.setPassword(BCrypt.hashpw(bo.getPassword()));
        user.setRoleIds(new Long[]{roleId});
        userService.insertUser(user);

        GsCustomerProfile profile = new GsCustomerProfile();
        profile.setUserId(user.getUserId());
        applyProfile(profile, bo);
        try {
            profileMapper.insert(profile);
        } catch (DuplicateKeyException e) {
            throw new ServiceException("客户资料已存在");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(GsCustomerBo bo) {
        GsTenantGuard.requireBrandTenant();
        requireCustomer(bo.getUserId());
        SysUserBo user = new SysUserBo();
        user.setUserId(bo.getUserId());
        user.setNickName(bo.getNickName());
        user.setPhonenumber(bo.getPhonenumber());
        user.setEmail(bo.getEmail());
        checkUserUnique(user);
        userService.updateUser(user);

        GsCustomerProfile profile = profileMapper.selectById(bo.getUserId());
        boolean exists = profile != null;
        if (!exists) {
            profile = new GsCustomerProfile();
            profile.setUserId(bo.getUserId());
        }
        applyProfile(profile, bo);
        if (exists) {
            profileMapper.updateById(profile);
        } else {
            profileMapper.insert(profile);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long userId, String status) {
        GsTenantGuard.requireBrandTenant();
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new ServiceException("状态取值不正确");
        }
        requireCustomer(userId);
        userService.updateUserStatus(userId, status);
        if ("1".equals(status)) {
            GsCustomerSessionUtil.logoutAfterCommit(userId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long userId, String password) {
        GsTenantGuard.requireBrandTenant();
        requireCustomer(userId);
        userService.resetUserPwd(userId, BCrypt.hashpw(password));
        GsCustomerSessionUtil.logoutAfterCommit(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void authorizeStores(GsCustomerAuthBo bo) {
        GsTenantGuard.requireBrandTenant();
        Set<Long> userIds = new HashSet<>(bo.getUserIds());
        Set<Long> storeIds = new HashSet<>(bo.getStoreIds());
        String mode = bo.getMode();
        if (!"replace".equals(mode) && storeIds.isEmpty()) {
            throw new ServiceException("请选择门店");
        }
        if (userIds.contains(null) || storeIds.contains(null)) {
            throw new ServiceException("账号或门店编号不能为空");
        }
        // 账号必须都是当前租户的客户账号
        Long roleId = findCustomerRoleId();
        long customers = roleId == null ? 0 : userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
            .eq(SysUserRole::getRoleId, roleId).in(SysUserRole::getUserId, userIds));
        long inTenant = customers == 0 ? 0 : userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
            .in(SysUser::getUserId, userIds));
        if (customers != userIds.size() || inTenant != userIds.size()) {
            throw new ServiceException("所选账号不全是当前租户的客户账号");
        }
        // 门店必须都在当前租户（框架已按租户和删除标志过滤）
        if (!storeIds.isEmpty() && storeMapper.selectCount(new LambdaQueryWrapper<org.dromara.gs.store.domain.GsStore>()
            .in(org.dromara.gs.store.domain.GsStore::getStoreId, storeIds)) != storeIds.size()) {
            throw new ServiceException("所选门店不全是当前租户的门店");
        }
        try {
            switch (mode) {
                case "remove" -> customerStoreMapper.delete(new LambdaQueryWrapper<GsCustomerStore>()
                    .in(GsCustomerStore::getUserId, userIds).in(GsCustomerStore::getStoreId, storeIds));
                case "add" -> {
                    Set<String> existing = customerStoreMapper.selectList(new LambdaQueryWrapper<GsCustomerStore>()
                            .in(GsCustomerStore::getUserId, userIds).in(GsCustomerStore::getStoreId, storeIds))
                        .stream().map(r -> r.getUserId() + ":" + r.getStoreId()).collect(Collectors.toSet());
                    insertGrants(userIds, storeIds, existing);
                }
                case "replace" -> {
                    customerStoreMapper.delete(new LambdaQueryWrapper<GsCustomerStore>()
                        .in(GsCustomerStore::getUserId, userIds));
                    insertGrants(userIds, storeIds, Set.of());
                }
                default -> throw new ServiceException("授权模式取值不正确");
            }
        } catch (DuplicateKeyException e) {
            throw new ServiceException("授权数据发生冲突，请刷新后重试");
        }
    }

    private void insertGrants(Set<Long> userIds, Set<Long> storeIds, Set<String> skip) {
        List<GsCustomerStore> rows = new ArrayList<>();
        for (Long userId : userIds) {
            for (Long storeId : storeIds) {
                if (skip.contains(userId + ":" + storeId)) {
                    continue;
                }
                GsCustomerStore row = new GsCustomerStore();
                row.setUserId(userId);
                row.setStoreId(storeId);
                rows.add(row);
            }
        }
        if (!rows.isEmpty()) {
            customerStoreMapper.insertBatch(rows);
        }
    }

    private void checkUserUnique(SysUserBo user) {
        if (user.getUserName() != null && !userService.checkUserNameUnique(user)) {
            throw new ServiceException("登录账号已存在");
        }
        if (StrUtil.isNotEmpty(user.getPhonenumber()) && !userService.checkPhoneUnique(user)) {
            throw new ServiceException("手机号码已存在");
        }
        if (StrUtil.isNotEmpty(user.getEmail()) && !userService.checkEmailUnique(user)) {
            throw new ServiceException("邮箱账号已存在");
        }
    }

    private void applyProfile(GsCustomerProfile profile, GsCustomerBo bo) {
        profile.setAccountKind(StrUtil.blankToDefault(bo.getAccountKind(), profile.getAccountKind() != null ? profile.getAccountKind() : "main"));
        profile.setAudioAllowed(StrUtil.blankToDefault(bo.getAudioAllowed(), profile.getAudioAllowed() != null ? profile.getAudioAllowed() : "0"));
        profile.setAttachmentAllowed(StrUtil.blankToDefault(bo.getAttachmentAllowed(), profile.getAttachmentAllowed() != null ? profile.getAttachmentAllowed() : "1"));
        profile.setAppealAllowed(StrUtil.blankToDefault(bo.getAppealAllowed(), profile.getAppealAllowed() != null ? profile.getAppealAllowed() : "1"));
    }

    private GsCustomerVo toVo(SysUser user, GsCustomerProfile profile) {
        GsCustomerVo vo = new GsCustomerVo();
        vo.setUserId(user.getUserId());
        vo.setUserName(user.getUserName());
        vo.setNickName(user.getNickName());
        vo.setPhonenumber(user.getPhonenumber());
        vo.setEmail(user.getEmail());
        vo.setStatus(user.getStatus());
        vo.setCreateTime(user.getCreateTime());
        vo.setAccountKind(profile != null ? profile.getAccountKind() : "main");
        vo.setAudioAllowed(profile != null ? profile.getAudioAllowed() : "0");
        vo.setAttachmentAllowed(profile != null ? profile.getAttachmentAllowed() : "1");
        vo.setAppealAllowed(profile != null ? profile.getAppealAllowed() : "1");
        return vo;
    }

    /** 账号必须是当前租户里带客户角色的用户，否则按不存在处理 */
    private SysUser requireCustomer(Long userId) {
        SysUser user = userId == null ? null : userMapper.selectById(userId);
        Long roleId = findCustomerRoleId();
        if (user == null || roleId == null || !userRoleMapper.exists(new LambdaQueryWrapper<SysUserRole>()
            .eq(SysUserRole::getUserId, userId).eq(SysUserRole::getRoleId, roleId))) {
            throw new ServiceException("客户账号不存在");
        }
        return user;
    }

    /** 当前租户的客户角色编号，没有返回 null */
    private Long findCustomerRoleId() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
            .select(SysRole::getRoleId).eq(SysRole::getRoleKey, CUSTOMER_ROLE_KEY).orderByAsc(SysRole::getRoleId));
        return CollUtil.isEmpty(roles) ? null : roles.get(0).getRoleId();
    }

    /** 租户级事务咨询锁，同一事务内重复获取不会阻塞；必须在事务内调用 */
    private void lockTenant(String tenantId) {
        jdbcTemplate.queryForList("select pg_advisory_xact_lock(hashtext(?))", "gs_customer_add:" + tenantId);
    }

    /**
     * 取当前租户的客户角色，没有就建。靠 {@link #lockTenant} 串行化同一租户的并发创建，避免建出两个角色。
     * 必须在事务内调用。
     */
    private Long ensureCustomerRole(String tenantId) {
        lockTenant(tenantId);
        Long roleId = findCustomerRoleId();
        if (roleId != null) {
            return roleId;
        }
        SysRoleBo role = new SysRoleBo();
        role.setRoleName("客户");
        role.setRoleKey(CUSTOMER_ROLE_KEY);
        role.setRoleSort(99);
        role.setDataScope("1");
        role.setMenuCheckStrictly(true);
        role.setDeptCheckStrictly(true);
        role.setStatus(SystemConstants.NORMAL);
        role.setMenuIds(CUSTOMER_ROLE_MENU_IDS);
        role.setRemark("神访客户账号默认角色，自动创建");
        roleService.insertRole(role);
        return role.getRoleId();
    }
}
