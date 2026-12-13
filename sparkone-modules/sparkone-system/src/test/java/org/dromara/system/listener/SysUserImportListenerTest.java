package org.dromara.system.listener;

import cn.idev.excel.FastExcel;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.excel.utils.ExcelUtil;
import org.dromara.system.domain.SysDept;
import org.dromara.system.domain.SysPost;
import org.dromara.system.domain.bo.SysUserBo;
import org.dromara.system.domain.vo.SysUserImportVo;
import org.dromara.system.domain.vo.SysUserVo;
import org.dromara.system.mapper.SysDeptMapper;
import org.dromara.system.mapper.SysPostMapper;
import org.dromara.system.service.ISysUserService;
import org.dromara.system.controller.system.SysUserController;
import jakarta.validation.Validation;
import org.springframework.mock.web.MockMultipartFile;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("dev")
@DisplayName("系统用户导入监听器单元测试")
class SysUserImportListenerTest {

    @BeforeAll
    static void initMybatisLambdaCache() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysDept.class);
        TableInfoHelper.initTableInfo(assistant, SysPost.class);
    }

    @Test
    @DisplayName("新增用户时按部门和岗位名称写入岗位关联")
    void invoke_newUserWithArrangedPost_setsPostIds() {
        AtomicReference<SysUserBo> insertedUser = new AtomicReference<>();
        AtomicReference<LambdaQueryWrapper<SysPost>> postQuery = new AtomicReference<>();
        SysDept dept = new SysDept();
        dept.setDeptId(2054L);
        dept.setDeptName("2054Foshan MixC World");
        SysPost post = new SysPost();
        post.setPostId(9001L);
        post.setDeptId(2054L);
        post.setPostName("Supervisor");

        ISysUserService userService = proxy(ISysUserService.class, (method, args) -> switch (method.getName()) {
            case "selectUserByUserName" -> null;
            case "insertUser" -> {
                insertedUser.set((SysUserBo) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        SysDeptMapper deptMapper = proxy(SysDeptMapper.class, (method, args) ->
            "selectList".equals(method.getName()) ? List.of(dept) : defaultValue(method.getReturnType()));
        SysPostMapper postMapper = proxy(SysPostMapper.class, (method, args) -> {
            if ("selectList".equals(method.getName())) {
                @SuppressWarnings("unchecked")
                LambdaQueryWrapper<SysPost> query = (LambdaQueryWrapper<SysPost>) args[0];
                postQuery.set(query);
                return List.of(post);
            }
            return defaultValue(method.getReturnType());
        });

        SysUserImportVo row = new SysUserImportVo();
        row.setDeptIdOrName("2054Foshan MixC World");
        row.setUserName("00706474");
        row.setNickName("Gao Wei");
        row.setPostName("Supervisor");

        SysUserImportListener listener = new SysUserImportListener(
            userService, deptMapper, postMapper, "encoded-password", false, 7L) {
            @Override
            void validateUser(SysUserBo user) {
                // 本测试只验证导入字段映射，不启动 Spring Validator。
            }
        };

        listener.invoke(row, null);

        assertThat(insertedUser.get()).isNotNull();
        assertThat(insertedUser.get().getDeptId()).isEqualTo(2054L);
        assertThat(insertedUser.get().getPostIds()).containsExactly(9001L);
        assertThat(postQuery.get()).isNotNull();
        assertThat(postQuery.get().getSqlSegment()).contains("dept_id", "post_name", "status");
        assertThat(postQuery.get().getParamNameValuePairs().values())
            .contains(2054L, "Supervisor", "0");
    }

    @Test
    @DisplayName("Excel 岗位列保留包含逗号的完整岗位名称")
    void excelPostColumn_withComma_readsCompleteName() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        FastExcel.write(output)
            .head(List.of(
                List.of("部门编号"),
                List.of("登录名称"),
                List.of("用户名称"),
                List.of("岗位")))
            .sheet("用户数据")
            .doWrite(List.of(List.of(
                "2033Changsha IFS",
                "00706500",
                "Test User",
                "Assistant Store Manager, CE")));

        List<SysUserImportVo> rows = ExcelUtil.importExcel(
            new ByteArrayInputStream(output.toByteArray()), SysUserImportVo.class);

        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.getDeptIdOrName()).isEqualTo("2033Changsha IFS");
            assertThat(row.getPostName()).isEqualTo("Assistant Store Manager, CE");
        });
    }

    @Test
    @DisplayName("部门下没有对应岗位时返回明确导入错误")
    void invoke_missingPost_reportsImportFailure() {
        AtomicReference<SysUserBo> insertedUser = new AtomicReference<>();
        SysDept dept = new SysDept();
        dept.setDeptId(2054L);

        ISysUserService userService = proxy(ISysUserService.class, (method, args) -> switch (method.getName()) {
            case "selectUserByUserName" -> null;
            case "insertUser" -> {
                insertedUser.set((SysUserBo) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        SysDeptMapper deptMapper = proxy(SysDeptMapper.class, (method, args) ->
            "selectList".equals(method.getName()) ? List.of(dept) : defaultValue(method.getReturnType()));
        SysPostMapper postMapper = proxy(SysPostMapper.class, (method, args) ->
            "selectList".equals(method.getName()) ? List.of() : defaultValue(method.getReturnType()));

        SysUserImportVo row = new SysUserImportVo();
        row.setDeptIdOrName("2054Foshan MixC World");
        row.setUserName("00706474");
        row.setNickName("Gao Wei");
        row.setPostName("Unknown Post");

        SysUserImportListener listener = new SysUserImportListener(
            userService, deptMapper, postMapper, "encoded-password", false, 7L) {
            @Override
            void validateUser(SysUserBo user) {
                // 本测试只验证岗位解析失败，不启动 Spring Validator。
            }
        };

        listener.invoke(row, null);

        assertThat(insertedUser.get()).isNull();
        assertThatThrownBy(() -> listener.getExcelResult().getAnalysis())
            .isInstanceOf(ServiceException.class)
            .hasMessageContaining("当前部门及上级部门中不存在正常状态的岗位：Unknown Post");
    }

    @Test
    @DisplayName("覆盖导入已有用户时补写岗位关联")
    void invoke_existingUserWithUpdateSupport_setsPostIds() {
        AtomicReference<SysUserBo> updatedUser = new AtomicReference<>();
        SysUserVo existing = new SysUserVo();
        existing.setUserId(42L);
        existing.setUserName("00706474");
        SysDept dept = new SysDept();
        dept.setDeptId(2054L);
        SysPost post = new SysPost();
        post.setPostId(9001L);
        post.setDeptId(2054L);

        ISysUserService userService = proxy(ISysUserService.class, (method, args) -> switch (method.getName()) {
            case "selectUserByUserName" -> existing;
            case "updateUser" -> {
                updatedUser.set((SysUserBo) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        SysDeptMapper deptMapper = proxy(SysDeptMapper.class, (method, args) ->
            "selectList".equals(method.getName()) ? List.of(dept) : defaultValue(method.getReturnType()));
        SysPostMapper postMapper = proxy(SysPostMapper.class, (method, args) ->
            "selectList".equals(method.getName()) ? List.of(post) : defaultValue(method.getReturnType()));

        SysUserImportVo row = new SysUserImportVo();
        row.setDeptIdOrName("2054Foshan MixC World");
        row.setUserName("00706474");
        row.setNickName("Gao Wei");
        row.setPostName("Supervisor");

        SysUserImportListener listener = new SysUserImportListener(
            userService, deptMapper, postMapper, "encoded-password", true, 7L) {
            @Override
            void validateUser(SysUserBo user) {
                // 本测试只验证覆盖导入的岗位映射，不启动 Spring Validator。
            }
        };

        listener.invoke(row, null);

        assertThat(updatedUser.get()).isNotNull();
        assertThat(updatedUser.get().getUserId()).isEqualTo(42L);
        assertThat(updatedUser.get().getPostIds()).containsExactly(9001L);
    }

    @Test
    @DisplayName("子部门导入用户时继承最近父部门的岗位")
    void invoke_childDeptWithParentPost_setsInheritedPostId() {
        AtomicReference<SysUserBo> insertedUser = new AtomicReference<>();
        SysDept childDept = new SysDept();
        childDept.setDeptId(2054L);
        childDept.setAncestors("0,100,200");
        SysPost parentPost = new SysPost();
        parentPost.setPostId(9001L);
        parentPost.setDeptId(200L);
        parentPost.setPostName("Supervisor");

        ISysUserService userService = proxy(ISysUserService.class, (method, args) -> switch (method.getName()) {
            case "selectUserByUserName" -> null;
            case "insertUser" -> {
                insertedUser.set((SysUserBo) args[0]);
                yield 1;
            }
            default -> defaultValue(method.getReturnType());
        });
        SysDeptMapper deptMapper = proxy(SysDeptMapper.class, (method, args) ->
            "selectList".equals(method.getName()) ? List.of(childDept) : defaultValue(method.getReturnType()));
        SysPostMapper postMapper = proxy(SysPostMapper.class, (method, args) -> {
            if (!"selectList".equals(method.getName())) {
                return defaultValue(method.getReturnType());
            }
            @SuppressWarnings("unchecked")
            LambdaQueryWrapper<SysPost> query = (LambdaQueryWrapper<SysPost>) args[0];
            query.getSqlSegment();
            return query.getParamNameValuePairs().containsValue(200L) ? List.of(parentPost) : List.of();
        });

        SysUserImportVo row = new SysUserImportVo();
        row.setDeptIdOrName("2054Foshan MixC World");
        row.setUserName("00706474");
        row.setNickName("Gao Wei");
        row.setPostName("Supervisor");

        SysUserImportListener listener = new SysUserImportListener(
            userService, deptMapper, postMapper, "encoded-password", false, 7L) {
            @Override
            void validateUser(SysUserBo user) {
                // 本测试只验证父部门岗位继承，不启动 Spring Validator。
            }
        };

        listener.invoke(row, null);

        assertThat(insertedUser.get()).isNotNull();
        assertThat(insertedUser.get().getPostIds()).containsExactly(9001L);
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

    private SysUserImportListener summaryListener() {
        ISysUserService users = proxy(ISysUserService.class, (method, args) -> {
            if ("selectUserByUserName".equals(method.getName()) && "duplicate".equals(args[0])) {
                SysUserVo existing = new SysUserVo();
                existing.setUserName("duplicate");
                return existing;
            }
            return "insertUser".equals(method.getName()) ? 1 : defaultValue(method.getReturnType());
        });
        return new SysUserImportListener(users,
            proxy(SysDeptMapper.class, (m, a) -> List.of()),
            proxy(SysPostMapper.class, (m, a) -> List.of()), "encoded-password", false, 7L) {
            @Override void validateUser(SysUserBo user) {
                try (var factory = Validation.buildDefaultValidatorFactory()) {
                    var violations = factory.getValidator().validate(user);
                    if (!violations.isEmpty()) throw new jakarta.validation.ConstraintViolationException(violations);
                }
            }
        };
    }

    private SysUserImportVo row(String username, String phone) {
        var row = new SysUserImportVo();
        row.setUserName(username);
        row.setNickName("QA import");
        row.setPhonenumber(phone);
        return row;
    }

    @Test
    void mixedImportReportsBothPersistedSuccessesAndFailedRows() {
        var listener = summaryListener();
        listener.invoke(row("valid", "13800000103"), null);
        listener.invoke(row("duplicate", "13800000103"), null);
        assertThat(listener.getExcelResult().getAnalysis())
            .contains("部分导入成功", "成功 1 条", "失败 1 条", "duplicate", "已存在");
    }

    @Test
    void invalidPhoneIsRejectedWithoutPreventingOtherValidRows() {
        var listener = summaryListener();
        listener.invoke(row("invalidphone", "123"), null);
        listener.invoke(row("valid", "13800000103"), null);
        assertThat(listener.getExcelResult().getAnalysis())
            .contains("成功 1 条", "失败 1 条", "手机号码格式不正确");
    }

    @Test
    void phoneValidationMatchesExistingUserFormAndAllowsOptionalEmptyValue() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var user = new SysUserBo();
            for (String phone : new String[]{null, "", "13800000103", "19900000103"}) {
                user.setPhonenumber(phone);
                assertThat(factory.getValidator().validateProperty(user, "phonenumber")).isEmpty();
            }
            for (String phone : new String[]{"123", "12800000103", "138000001030", "13800000abc"}) {
                user.setPhonenumber(phone);
                assertThat(factory.getValidator().validateProperty(user, "phonenumber")).isNotEmpty();
            }
        }
    }

    @Test
    void headerOnlyWorkbookCannotReportSuccessForZeroRows() {
        var listener = summaryListener();
        assertThatThrownBy(() -> listener.getExcelResult().getAnalysis())
            .isInstanceOf(ServiceException.class).hasMessageContaining("没有可导入的数据");
    }

    @Test
    void allFailedRowsStillReportFailureWithAccurateCounts() {
        var listener = summaryListener();
        listener.invoke(row("duplicate", null), null);
        assertThatThrownBy(() -> listener.getExcelResult().getAnalysis())
            .isInstanceOf(ServiceException.class).hasMessageContaining("成功 0 条").hasMessageContaining("失败 1 条");
    }

    @Test
    void emptyMultipartHasActionableMessage() {
        var controller = new SysUserController(null, null, null, null, null);
        assertThatThrownBy(() -> controller.importData(new MockMultipartFile("file", "empty.xlsx", null, new byte[0]), false))
            .isInstanceOf(ServiceException.class).hasMessageContaining("文件不能为空");
    }

    @Test
    void textRenamedToXlsxIsNotAutoParsedAsCsv() {
        var controller = new SysUserController(null, null, null, null, null);
        assertThatThrownBy(() -> controller.importData(new MockMultipartFile("file", "renamed.xlsx", null,
            "not an Excel workbook".getBytes(StandardCharsets.UTF_8)), false))
            .isInstanceOf(ServiceException.class).hasMessageContaining("有效的xls或xlsx");
    }

    @Test
    void validXlsAndXlsxAreStillParsedAsWorkbooks() throws Exception {
        byte[] xls;
        try (var workbook = new HSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("登录名称");
            sheet.createRow(1).createCell(0).setCellValue("xls-user");
            workbook.write(output); xls = output.toByteArray();
        }
        var xlsx = new ByteArrayOutputStream();
        FastExcel.write(xlsx, SysUserImportVo.class).sheet().doWrite(List.of(row("xlsx-user", null)));
        // Suppress constructor dependencies only; use a real row listener to verify
        // that both workbook formats reach parsing, rather than a filename allowlist.
        for (byte[] bytes : List.of(xls, xlsx.toByteArray())) {
            var real = summaryListener();
            try (var construction = org.mockito.Mockito.mockConstruction(SysUserImportListener.class, (mock, context) -> {
                org.mockito.Mockito.doAnswer(call -> { real.invoke(call.getArgument(0), call.getArgument(1)); return null; })
                    .when(mock).invoke(org.mockito.ArgumentMatchers.any(SysUserImportVo.class), org.mockito.ArgumentMatchers.any());
                org.mockito.Mockito.when(mock.getExcelResult()).thenAnswer(call -> real.getExcelResult());
                org.mockito.Mockito.when(mock.hasNext(org.mockito.ArgumentMatchers.any())).thenReturn(true);
            })) {
                var controller = new SysUserController(null, null, null, null, null);
                // XLS fixture has no nickname: the listener must report its row
                // validation error instead of rejecting the workbook format.
                if (bytes == xls) {
                    assertThatThrownBy(() -> controller.importData(new MockMultipartFile("file", "users.xls", null, bytes), false))
                        .isInstanceOf(ServiceException.class).hasMessageContaining("用户昵称不能为空");
                } else {
                    assertThat(controller.importData(new MockMultipartFile("file", "users.xlsx", null, bytes), false).getMsg())
                        .contains("成功 1 条");
                }
            }
        }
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
