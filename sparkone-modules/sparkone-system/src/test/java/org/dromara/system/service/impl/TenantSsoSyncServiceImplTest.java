package org.dromara.system.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.system.domain.SysDept;
import org.dromara.system.domain.SysSocial;
import org.dromara.system.domain.SysTenantSsoSyncLog;
import org.dromara.system.domain.SysUser;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.domain.vo.SysTenantVo;
import org.dromara.system.mapper.SysDeptMapper;
import org.dromara.system.mapper.SysSocialMapper;
import org.dromara.system.mapper.SysUserMapper;
import org.dromara.system.service.ISysTenantService;
import org.dromara.system.sso.dto.PlatformDept;
import org.dromara.system.sso.dto.PlatformUser;
import org.dromara.system.sso.fetcher.PlatformUserFetcher;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("dev")
@DisplayName("租户 SSO 通讯录同步单元测试")
class TenantSsoSyncServiceImplTest {

    private static final String TENANT_ID = "000001";

    @BeforeAll
    static void initMybatisLambdaCache() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
        TableInfoHelper.initTableInfo(assistant, SysSocial.class);
        TableInfoHelper.initTableInfo(assistant, SysDept.class);
    }

    @Test
    @DisplayName("企微同步更新已有员工资料并保留角色，同时停用未返回员工")
    void syncUsers_wecomExistingUser_updatesProfileKeepsRolesAndDisablesMissingUsers() {
        AtomicInteger userInserts = new AtomicInteger();
        AtomicReference<SysUser> existingUserUpdate = new AtomicReference<>();
        AtomicInteger missingUserDisables = new AtomicInteger();
        AtomicInteger socialListCalls = new AtomicInteger();

        SysUser existingUser = user(100L, "本地原姓名");
        existingUser.setDeptId(10L);
        existingUser.setPhonenumber("13900000000");
        SysSocial currentBinding = social(100L, "wecom-u100");
        SysSocial missingBinding = social(200L, "wecom-u200");

        SysUserMapper userMapper = proxy(SysUserMapper.class, (method, args) -> switch (method.getName()) {
            case "selectById" -> existingUser;
            case "insert" -> {
                userInserts.incrementAndGet();
                yield 1;
            }
            case "update" -> {
                missingUserDisables.incrementAndGet();
                yield 1;
            }
            case "updateById" -> {
                existingUserUpdate.set((SysUser) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        SysSocialMapper socialMapper = proxy(SysSocialMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> currentBinding;
            case "selectList" -> socialListCalls.incrementAndGet() == 1
                ? List.of(currentBinding)
                : List.of(currentBinding, missingBinding);
            case "updateById", "insert" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        ISysTenantService tenantService = proxy(ISysTenantService.class,
            (method, args) -> "queryByTenantId".equals(method.getName()) ? tenant() : defaultValue(method.getReturnType()));

        PlatformUser remote = new PlatformUser("wecom-u100", null, "企微新姓名", "13800000000", null, "2");
        PlatformUserFetcher fetcher = fetcher(List.of(remote));
        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();

        service(userMapper, socialMapper, tenantService)
            .syncUsers(config(), TENANT_ID, "wecom", fetcher, Map.of("2", 20L), syncLog);

        // 只按原 user_id 更新 sys_user；同步服务不操作 sys_user_role，原角色关联不会被覆盖。
        assertThat(existingUserUpdate.get()).isNotNull();
        assertThat(existingUserUpdate.get().getUserId()).isEqualTo(100L);
        assertThat(existingUserUpdate.get().getNickName()).isEqualTo("企微新姓名");
        assertThat(existingUserUpdate.get().getPhonenumber()).isEqualTo("13800000000");
        assertThat(existingUserUpdate.get().getDeptId()).isEqualTo(20L);
        assertThat(missingUserDisables).hasValue(1);
        assertThat(userInserts).hasValue(0);
        assertThat(currentBinding.getUserId()).isEqualTo(100L);
        assertThat(syncLog.getCreatedCount()).isZero();
        assertThat(syncLog.getUpdatedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("已停用企微员工重新出现时更新资料但保持停用")
    void syncUsers_wecomDisabledEmployeeReappears_updatesProfileButKeepsDisabled() {
        AtomicInteger userInserts = new AtomicInteger();
        AtomicInteger missingUserDisables = new AtomicInteger();
        AtomicReference<SysUser> profileUpdate = new AtomicReference<>();
        AtomicInteger socialListCalls = new AtomicInteger();

        SysUser existingUser = user(250L, "本地原姓名");
        existingUser.setStatus("1");
        SysSocial currentBinding = social(250L, "wecom-u250");

        SysUserMapper userMapper = proxy(SysUserMapper.class, (method, args) -> switch (method.getName()) {
            case "selectById" -> existingUser;
            case "insert" -> {
                userInserts.incrementAndGet();
                yield 1;
            }
            case "update" -> {
                missingUserDisables.incrementAndGet();
                yield 1;
            }
            case "updateById" -> {
                profileUpdate.set((SysUser) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        SysSocialMapper socialMapper = proxy(SysSocialMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> currentBinding;
            case "selectList" -> {
                socialListCalls.incrementAndGet();
                yield List.of(currentBinding);
            }
            case "updateById", "insert" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        ISysTenantService tenantService = proxy(ISysTenantService.class,
            (method, args) -> "queryByTenantId".equals(method.getName()) ? tenant() : defaultValue(method.getReturnType()));

        PlatformUser remote = new PlatformUser("wecom-u250", null, "企微新姓名", "13800000250", null, "2");
        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();

        service(userMapper, socialMapper, tenantService)
            .syncUsers(config(), TENANT_ID, "wecom", fetcher(List.of(remote)), Map.of("2", 20L), syncLog);

        assertThat(userInserts).hasValue(0);
        assertThat(missingUserDisables).hasValue(0);
        assertThat(profileUpdate.get()).isNotNull();
        assertThat(profileUpdate.get().getUserId()).isEqualTo(250L);
        assertThat(profileUpdate.get().getStatus()).isNull();
        assertThat(profileUpdate.get().getNickName()).isEqualTo("企微新姓名");
        assertThat(profileUpdate.get().getPhonenumber()).isEqualTo("13800000250");
        assertThat(profileUpdate.get().getDeptId()).isEqualTo(20L);
        assertThat(currentBinding.getUserId()).isEqualTo(250L);
        assertThat(socialListCalls).hasValue(2);
        assertThat(syncLog.getUpdatedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("企微不返回手机号时按唯一姓名复用原员工并保留角色")
    void syncUsers_wecomWithoutMobile_reusesUniqueLocalEmployee() {
        AtomicInteger userInserts = new AtomicInteger();
        AtomicInteger userUpdates = new AtomicInteger();
        AtomicReference<SysSocial> insertedSocial = new AtomicReference<>();
        SysUser existingUser = user(300L, "张三");

        SysUserMapper userMapper = proxy(SysUserMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> null;
            case "selectList" -> List.of(existingUser);
            case "insert" -> {
                userInserts.incrementAndGet();
                yield 1;
            }
            case "update", "updateById" -> {
                userUpdates.incrementAndGet();
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        SysSocialMapper socialMapper = proxy(SysSocialMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> null;
            case "selectList" -> List.of();
            case "insert" -> {
                insertedSocial.set((SysSocial) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        ISysTenantService tenantService = proxy(ISysTenantService.class,
            (method, args) -> "queryByTenantId".equals(method.getName()) ? tenant() : defaultValue(method.getReturnType()));
        PlatformUser remote = new PlatformUser("wecom-u300", null, "张三", null, null, "2");

        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();
        service(userMapper, socialMapper, tenantService)
            .syncUsers(config(), TENANT_ID, "wecom", fetcher(List.of(remote)), Map.of("2", 20L), syncLog);

        assertThat(userInserts).hasValue(0);
        assertThat(userUpdates).hasValue(1);
        assertThat(insertedSocial.get()).isNotNull();
        assertThat(insertedSocial.get().getUserId()).isEqualTo(300L);
        assertThat(syncLog.getCreatedCount()).isZero();
    }

    @Test
    @DisplayName("企微新员工手机号不可入库时仍创建用户和绑定")
    void syncUsers_wecomNewEmployeeWithUnsupportedMobile_insertsUserAndBinding() {
        AtomicInteger userInserts = new AtomicInteger();
        AtomicInteger userUpdates = new AtomicInteger();
        AtomicReference<SysUser> insertedUser = new AtomicReference<>();
        AtomicReference<SysSocial> insertedSocial = new AtomicReference<>();

        SysUserMapper userMapper = proxy(SysUserMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> null;
            case "selectList" -> List.of();
            case "insert" -> {
                SysUser inserted = (SysUser) args[0];
                inserted.setUserId(400L);
                insertedUser.set(inserted);
                userInserts.incrementAndGet();
                yield 1;
            }
            case "update", "updateById" -> {
                userUpdates.incrementAndGet();
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        SysSocialMapper socialMapper = proxy(SysSocialMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> null;
            case "selectList" -> List.of();
            case "insert" -> {
                insertedSocial.set((SysSocial) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        ISysTenantService tenantService = proxy(ISysTenantService.class,
            (method, args) -> "queryByTenantId".equals(method.getName()) ? tenant() : defaultValue(method.getReturnType()));
        PlatformUser remote = new PlatformUser("wecom-u400", null, "李四", "+852 6123 4567", null, "2");

        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();
        service(userMapper, socialMapper, tenantService)
            .syncUsers(config(), TENANT_ID, "wecom", fetcher(List.of(remote)), Map.of("2", 20L), syncLog);

        assertThat(userInserts).hasValue(1);
        assertThat(userUpdates).hasValue(0);
        assertThat(insertedUser.get().getPhonenumber()).isEmpty();
        assertThat(insertedSocial.get()).isNotNull();
        assertThat(insertedSocial.get().getUserId()).isEqualTo(400L);
        assertThat(syncLog.getCreatedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("企微新员工手机号已被绑定时使用外部 ID 用户名并跳过手机号")
    void syncUsers_wecomNewEmployeeWithBoundDuplicateMobile_usesExternalIdUsername() {
        SysUser occupiedUser = user(450L, "已有员工");
        occupiedUser.setPhonenumber("13800000450");
        SysSocial occupiedBinding = social(450L, "wecom-u450");
        AtomicReference<SysUser> insertedUser = new AtomicReference<>();

        SysUserMapper userMapper = proxy(SysUserMapper.class, (method, args) -> switch (method.getName()) {
            case "selectList" -> List.of(occupiedUser);
            case "exists" -> true;
            case "insert" -> {
                SysUser inserted = (SysUser) args[0];
                inserted.setUserId(451L);
                insertedUser.set(inserted);
                yield 1;
            }
            case "update" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        AtomicInteger socialListCalls = new AtomicInteger();
        SysSocialMapper socialMapper = proxy(SysSocialMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> null;
            case "exists" -> true;
            case "selectList" -> socialListCalls.incrementAndGet() == 1 ? List.of() : List.of(occupiedBinding);
            case "insert" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        ISysTenantService tenantService = proxy(ISysTenantService.class,
            (method, args) -> "queryByTenantId".equals(method.getName()) ? tenant() : defaultValue(method.getReturnType()));
        PlatformUser remote = new PlatformUser(
            "wecom-u451", null, "新员工", "13800000450", null, "2");
        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();

        service(userMapper, socialMapper, tenantService)
            .syncUsers(config(), TENANT_ID, "wecom", fetcher(List.of(remote)), Map.of("2", 20L), syncLog);

        assertThat(insertedUser.get()).isNotNull();
        assertThat(insertedUser.get().getUserName()).isEqualTo("tenant_wecom_wecom-u451");
        assertThat(insertedUser.get().getPhonenumber()).isEmpty();
        assertThat(syncLog.getCreatedCount()).isEqualTo(1);
        assertThat(syncLog.getFailedCount()).isZero();
    }

    @Test
    @DisplayName("企微同一批两个同名无手机号员工创建独立账号")
    void syncUsers_wecomTwoSameNameEmployees_createsSeparateUsers() {
        List<SysUser> users = new ArrayList<>();
        List<SysSocial> socials = new ArrayList<>();
        AtomicInteger nextUserId = new AtomicInteger(500);

        SysUserMapper userMapper = proxy(SysUserMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> null;
            case "selectList" -> new ArrayList<>(users);
            case "insert" -> {
                SysUser inserted = (SysUser) args[0];
                inserted.setUserId((long) nextUserId.getAndIncrement());
                users.add(inserted);
                yield 1;
            }
            case "update", "updateById" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        AtomicInteger socialListCalls = new AtomicInteger();
        SysSocialMapper socialMapper = proxy(SysSocialMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> null;
            case "selectList" -> socialListCalls.incrementAndGet() <= 2 ? List.of() : new ArrayList<>(socials);
            case "insert" -> {
                socials.add((SysSocial) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        ISysTenantService tenantService = proxy(ISysTenantService.class,
            (method, args) -> "queryByTenantId".equals(method.getName()) ? tenant() : defaultValue(method.getReturnType()));
        List<PlatformUser> remote = List.of(
            new PlatformUser("wecom-u501", null, "张伟", null, null, "2"),
            new PlatformUser("wecom-u502", null, "张伟", null, null, "3"));
        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();

        service(userMapper, socialMapper, tenantService)
            .syncUsers(config(), TENANT_ID, "wecom", fetcher(remote), Map.of("2", 20L, "3", 30L), syncLog);

        assertThat(users).hasSize(2);
        assertThat(socials).extracting(SysSocial::getUserId).containsExactly(500L, 501L);
        assertThat(syncLog.getCreatedCount()).isEqualTo(2);
        assertThat(syncLog.getFailedCount()).isZero();
    }

    @Test
    @DisplayName("已有两个企微绑定共用同一用户时自动拆分后一个绑定")
    void syncUsers_wecomExistingSharedBindings_splitsSecondBinding() {
        SysUser sharedUser = user(650L, "张伟");
        SysSocial firstBinding = social(650L, "wecom-u650");
        SysSocial secondBinding = social(650L, "wecom-u651");
        AtomicInteger insertedUsers = new AtomicInteger();
        SysUserMapper userMapper = proxy(SysUserMapper.class, (method, args) -> switch (method.getName()) {
            case "selectById" -> sharedUser;
            case "insert" -> {
                SysUser inserted = (SysUser) args[0];
                inserted.setUserId(651L);
                insertedUsers.incrementAndGet();
                yield 1;
            }
            case "update", "updateById" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        AtomicInteger socialOneCalls = new AtomicInteger();
        AtomicInteger socialListCalls = new AtomicInteger();
        SysSocialMapper socialMapper = proxy(SysSocialMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> socialOneCalls.incrementAndGet() == 1 ? firstBinding : secondBinding;
            case "selectList" -> switch (socialListCalls.incrementAndGet()) {
                case 1 -> List.of(firstBinding);
                case 2 -> List.of(secondBinding);
                default -> List.of(firstBinding, secondBinding);
            };
            case "updateById" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        ISysTenantService tenantService = proxy(ISysTenantService.class,
            (method, args) -> "queryByTenantId".equals(method.getName()) ? tenant() : defaultValue(method.getReturnType()));
        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();

        service(userMapper, socialMapper, tenantService).syncUsers(
            config(), TENANT_ID, "wecom", fetcher(List.of(
                new PlatformUser("wecom-u650", null, "张伟", null, null, "2"),
                new PlatformUser("wecom-u651", null, "张伟", null, null, "3"))),
            Map.of("2", 20L, "3", 30L), syncLog);

        assertThat(insertedUsers).hasValue(1);
        assertThat(firstBinding.getUserId()).isEqualTo(650L);
        assertThat(secondBinding.getUserId()).isEqualTo(651L);
        assertThat(syncLog.getCreatedCount()).isEqualTo(1);
        assertThat(syncLog.getFailedCount()).isZero();
    }

    @Test
    @DisplayName("本地已有多个同名用户时为企微新员工创建独立账号")
    void syncUsers_wecomMultipleLocalSameNameUsers_createsNewUser() {
        AtomicReference<SysUser> insertedUser = new AtomicReference<>();
        List<SysUser> sameNameUsers = List.of(user(701L, "张伟"), user(702L, "张伟"));
        SysUserMapper userMapper = proxy(SysUserMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> null;
            case "selectList" -> sameNameUsers;
            case "insert" -> {
                SysUser inserted = (SysUser) args[0];
                inserted.setUserId(703L);
                insertedUser.set(inserted);
                yield 1;
            }
            case "update" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        SysSocialMapper socialMapper = proxy(SysSocialMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> null;
            case "selectList" -> List.of();
            case "insert" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        ISysTenantService tenantService = proxy(ISysTenantService.class,
            (method, args) -> "queryByTenantId".equals(method.getName()) ? tenant() : defaultValue(method.getReturnType()));
        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();

        service(userMapper, socialMapper, tenantService).syncUsers(
            config(), TENANT_ID, "wecom",
            fetcher(List.of(new PlatformUser("wecom-u703", null, "张伟", null, null, "2"))),
            Map.of("2", 20L), syncLog);

        assertThat(insertedUser.get()).isNotNull();
        assertThat(insertedUser.get().getUserId()).isEqualTo(703L);
        assertThat(syncLog.getCreatedCount()).isEqualTo(1);
        assertThat(syncLog.getFailedCount()).isZero();
    }

    @Test
    @DisplayName("企微回写已被占用的手机号时跳过手机号但继续更新资料")
    void syncUsers_wecomDuplicateMobile_skipsMobileUpdate() {
        AtomicReference<SysUser> profileUpdate = new AtomicReference<>();
        SysUser existingUser = user(600L, "原姓名");
        SysSocial currentBinding = social(600L, "wecom-u600");

        SysUserMapper userMapper = proxy(SysUserMapper.class, (method, args) -> switch (method.getName()) {
            case "selectById" -> existingUser;
            case "exists" -> true;
            case "updateById" -> {
                profileUpdate.set((SysUser) args[0]);
                yield 1;
            }
            case "update" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        AtomicInteger socialListCalls = new AtomicInteger();
        SysSocialMapper socialMapper = proxy(SysSocialMapper.class, (method, args) -> switch (method.getName()) {
            case "selectOne" -> currentBinding;
            case "selectList" -> {
                socialListCalls.incrementAndGet();
                yield List.of(currentBinding);
            }
            case "updateById" -> 1;
            default -> defaultValue(method.getReturnType());
        });
        ISysTenantService tenantService = proxy(ISysTenantService.class,
            (method, args) -> "queryByTenantId".equals(method.getName()) ? tenant() : defaultValue(method.getReturnType()));
        PlatformUser remote = new PlatformUser("wecom-u600", null, "新姓名", "+86 138-0000-0600", null, "2");
        SysTenantSsoSyncLog syncLog = new SysTenantSsoSyncLog();

        service(userMapper, socialMapper, tenantService)
            .syncUsers(config(), TENANT_ID, "wecom", fetcher(List.of(remote)), Map.of("2", 20L), syncLog);

        assertThat(profileUpdate.get()).isNotNull();
        assertThat(profileUpdate.get().getNickName()).isEqualTo("新姓名");
        assertThat(profileUpdate.get().getPhonenumber()).isNull();
        assertThat(syncLog.getFailedCount()).isZero();
    }

    @Test
    @DisplayName("企微部门同步保留 ID、更新资料并停用远端缺失部门")
    void syncDepts_wecom_keepsIdsUpdatesProfilesAndDisablesMissingOnes() {
        AtomicInteger deletes = new AtomicInteger();
        AtomicInteger inserts = new AtomicInteger();
        List<SysDept> updates = new ArrayList<>();
        SysDept existingRoot = new SysDept();
        existingRoot.setDeptId(10L);
        existingRoot.setTenantId(TENANT_ID);
        existingRoot.setSsoSource("wecom");
        existingRoot.setSsoExternalId("1");
        existingRoot.setDeptName("原根部门");
        existingRoot.setParentId(0L);
        existingRoot.setOrderNum(9);
        existingRoot.setStatus("0");
        existingRoot.setAncestors("0");
        SysDept staleDept = new SysDept();
        staleDept.setDeptId(99L);
        staleDept.setTenantId(TENANT_ID);
        staleDept.setSsoSource("wecom");
        staleDept.setSsoExternalId("99");
        staleDept.setStatus("0");

        SysDeptMapper deptMapper = proxy(SysDeptMapper.class, (method, args) -> switch (method.getName()) {
            case "selectList" -> List.of(existingRoot, staleDept);
            case "selectById" -> existingRoot;
            case "delete" -> {
                deletes.incrementAndGet();
                yield 1;
            }
            case "insert" -> {
                SysDept inserted = (SysDept) args[0];
                inserted.setDeptId("2".equals(inserted.getSsoExternalId()) ? 20L : 11L);
                inserts.incrementAndGet();
                yield 1;
            }
            case "updateById" -> {
                updates.add((SysDept) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        PlatformUserFetcher fetcher = new PlatformUserFetcher() {
            @Override
            public String platform() {
                return "wecom";
            }

            @Override
            public List<PlatformDept> fetchDepts(SysTenantSsoConfigVo cfg) {
                return List.of(
                    new PlatformDept("1", null, "企微根部门", 1),
                    new PlatformDept("2", "1", "新增子部门", 2));
            }

            @Override
            public List<PlatformUser> fetchUsers(SysTenantSsoConfigVo cfg) {
                return List.of();
            }
        };
        TenantSsoSyncServiceImpl service = new TenantSsoSyncServiceImpl(
            null, null, deptMapper, null, null, null, null, List.of());

        Map<String, Long> idMap = service.syncDepts(config(), "wecom", fetcher);

        assertThat(deletes).hasValue(0);
        assertThat(inserts).hasValue(1);
        assertThat(idMap).containsEntry("1", 10L).containsEntry("2", 20L);
        assertThat(idMap).doesNotContainKey("99");
        assertThat(updates).anySatisfy(update -> {
            assertThat(update.getDeptId()).isEqualTo(10L);
            assertThat(update.getDeptName()).isEqualTo("企微根部门");
            assertThat(update.getOrderNum()).isEqualTo(1);
        }).anySatisfy(update -> {
            assertThat(update.getDeptId()).isEqualTo(99L);
            assertThat(update.getStatus()).isEqualTo("1");
        });
    }

    @Test
    @DisplayName("企微部门换父级时同步重算 parentId 和 ancestors")
    void syncDepts_wecomReparent_recalculatesHierarchy() {
        SysDept oldParent = dept(10L, "1", 0L, "0");
        SysDept moved = dept(20L, "2", 10L, "0,10");
        SysDept newParent = dept(30L, "3", 0L, "0");
        List<SysDept> existing = List.of(oldParent, moved, newParent);
        List<SysDept> updates = new ArrayList<>();
        SysDeptMapper deptMapper = proxy(SysDeptMapper.class, (method, args) -> switch (method.getName()) {
            case "selectList" -> existing;
            case "selectById" -> existing.stream()
                .filter(dept -> dept.getDeptId().equals(args[0]))
                .findFirst().orElse(null);
            case "updateById" -> {
                updates.add((SysDept) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        PlatformUserFetcher fetcher = new PlatformUserFetcher() {
            @Override
            public String platform() {
                return "wecom";
            }

            @Override
            public List<PlatformDept> fetchDepts(SysTenantSsoConfigVo cfg) {
                return List.of(
                    new PlatformDept("1", null, "旧父部门", 1),
                    new PlatformDept("3", null, "新父部门", 2),
                    new PlatformDept("2", "3", "移动部门", 3));
            }

            @Override
            public List<PlatformUser> fetchUsers(SysTenantSsoConfigVo cfg) {
                return List.of();
            }
        };

        new TenantSsoSyncServiceImpl(null, null, deptMapper, null, null, null, null, List.of())
            .syncDepts(config(), "wecom", fetcher);

        assertThat(updates).anySatisfy(update -> {
            assertThat(update.getDeptId()).isEqualTo(20L);
            assertThat(update.getParentId()).isEqualTo(30L);
            assertThat(update.getAncestors()).isEqualTo("0,30");
        });
    }

    private TenantSsoSyncServiceImpl service(SysUserMapper userMapper, SysSocialMapper socialMapper,
                                             ISysTenantService tenantService) {
        return new TenantSsoSyncServiceImpl(
            null, null, null, userMapper, socialMapper, tenantService, null, List.of());
    }

    private PlatformUserFetcher fetcher(List<PlatformUser> users) {
        return new PlatformUserFetcher() {
            @Override
            public String platform() {
                return "wecom";
            }

            @Override
            public List<PlatformDept> fetchDepts(SysTenantSsoConfigVo cfg) {
                return List.of();
            }

            @Override
            public List<PlatformUser> fetchUsers(SysTenantSsoConfigVo cfg) {
                return users;
            }
        };
    }

    private SysTenantSsoConfigVo config() {
        SysTenantSsoConfigVo cfg = new SysTenantSsoConfigVo();
        cfg.setTenantId(TENANT_ID);
        return cfg;
    }

    private SysTenantVo tenant() {
        SysTenantVo tenant = new SysTenantVo();
        tenant.setTenantId(TENANT_ID);
        tenant.setTenantCode("tenant");
        return tenant;
    }

    private SysUser user(Long userId, String nickName) {
        SysUser user = new SysUser();
        user.setUserId(userId);
        user.setNickName(nickName);
        user.setStatus("0");
        return user;
    }

    private SysDept dept(Long deptId, String externalId, Long parentId, String ancestors) {
        SysDept dept = new SysDept();
        dept.setDeptId(deptId);
        dept.setTenantId(TENANT_ID);
        dept.setSsoSource("wecom");
        dept.setSsoExternalId(externalId);
        dept.setParentId(parentId);
        dept.setAncestors(ancestors);
        dept.setDeptName(externalId);
        dept.setOrderNum(0);
        dept.setStatus("0");
        return dept;
    }

    private SysSocial social(Long userId, String externalId) {
        SysSocial social = new SysSocial();
        social.setUserId(userId);
        social.setTenantId(TENANT_ID);
        social.setSource("wecom");
        social.setOpenId(externalId);
        social.setAuthId("wecom_" + externalId);
        social.setAccessToken("");
        return social;
    }

    @SuppressWarnings("unchecked")
    private <T> T proxy(Class<T> type, Invocation invocation) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
            (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    return switch (method.getName()) {
                        case "toString" -> type.getSimpleName() + "Proxy";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> null;
                    };
                }
                return invocation.invoke(method, args);
            });
    }

    private Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return '\0';
        }
        return 0;
    }

    @FunctionalInterface
    private interface Invocation {
        Object invoke(Method method, Object[] args);
    }
}
