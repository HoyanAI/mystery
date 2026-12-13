package org.dromara.system.listener;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.BCrypt;
import cn.hutool.http.HtmlUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import cn.idev.excel.context.AnalysisContext;
import cn.idev.excel.event.AnalysisEventListener;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.dromara.common.core.constant.SystemConstants;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.SpringUtils;
import org.dromara.common.core.utils.StreamUtils;
import org.dromara.common.core.utils.ValidatorUtils;
import org.dromara.common.excel.core.ExcelListener;
import org.dromara.common.excel.core.ExcelResult;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.system.domain.SysDept;
import org.dromara.system.domain.SysPost;
import org.dromara.system.domain.bo.SysUserBo;
import org.dromara.system.domain.vo.SysUserImportVo;
import org.dromara.system.domain.vo.SysUserVo;
import org.dromara.system.mapper.SysDeptMapper;
import org.dromara.system.mapper.SysPostMapper;
import org.dromara.system.service.ISysConfigService;
import org.dromara.system.service.ISysUserService;
import org.dromara.system.utils.DeptHierarchyUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * 系统用户自定义导入
 *
 * @author Lion Li
 */
@Slf4j
public class SysUserImportListener extends AnalysisEventListener<SysUserImportVo> implements ExcelListener<SysUserImportVo> {

    private final ISysUserService userService;

    private final SysDeptMapper deptMapper;

    private final SysPostMapper postMapper;

    private final String password;

    private final Boolean isUpdateSupport;

    private final Long operUserId;

    private int successNum = 0;
    private int failureNum = 0;
    private final StringBuilder successMsg = new StringBuilder();
    private final StringBuilder failureMsg = new StringBuilder();

    public SysUserImportListener(Boolean isUpdateSupport) {
        this(SpringUtils.getBean(ISysUserService.class),
            SpringUtils.getBean(SysDeptMapper.class),
            SpringUtils.getBean(SysPostMapper.class),
            BCrypt.hashpw(SpringUtils.getBean(ISysConfigService.class).selectConfigByKey("sys.user.initPassword")),
            isUpdateSupport,
            LoginHelper.getUserId());
    }

    SysUserImportListener(ISysUserService userService, SysDeptMapper deptMapper, SysPostMapper postMapper,
                          String password, Boolean isUpdateSupport, Long operUserId) {
        this.userService = userService;
        this.deptMapper = deptMapper;
        this.postMapper = postMapper;
        this.password = password;
        this.isUpdateSupport = isUpdateSupport;
        this.operUserId = operUserId;
    }

    @Override
    public void invoke(SysUserImportVo userVo, AnalysisContext context) {
        SysUserVo sysUser = this.userService.selectUserByUserName(userVo.getUserName());
        try {
            // 验证是否存在这个用户
            if (ObjectUtil.isNull(sysUser)) {
                SysUserBo user = BeanUtil.toBean(userVo, SysUserBo.class);
                SysDept dept = resolveDept(userVo.getDeptIdOrName());
                user.setDeptId(ObjectUtil.isNull(dept) ? null : dept.getDeptId());
                user.setPostIds(resolvePostIds(userVo.getPostName(), dept));
                validateUser(user);
                user.setPassword(password);
                user.setCreateBy(operUserId);
                userService.insertUser(user);
                successNum++;
                successMsg.append("<br/>").append(successNum).append("、账号 ").append(user.getUserName()).append(" 导入成功");
            } else if (isUpdateSupport) {
                Long userId = sysUser.getUserId();
                SysUserBo user = BeanUtil.toBean(userVo, SysUserBo.class);
                user.setUserId(userId);
                SysDept dept = resolveDept(userVo.getDeptIdOrName());
                user.setDeptId(ObjectUtil.isNull(dept) ? null : dept.getDeptId());
                user.setPostIds(resolvePostIds(userVo.getPostName(), dept));
                validateUser(user);
                userService.checkUserAllowed(user.getUserId());
                userService.checkUserDataScope(user.getUserId());
                user.setUpdateBy(operUserId);
                userService.updateUser(user);
                successNum++;
                successMsg.append("<br/>").append(successNum).append("、账号 ").append(user.getUserName()).append(" 更新成功");
            } else {
                failureNum++;
                failureMsg.append("<br/>").append(failureNum).append("、账号 ").append(sysUser.getUserName()).append(" 已存在");
            }
        } catch (Exception e) {
            failureNum++;
            String msg = "<br/>" + failureNum + "、账号 " + HtmlUtil.cleanHtmlTag(userVo.getUserName()) + " 导入失败：";
            String message = e.getMessage();
            if (e instanceof ConstraintViolationException cvException) {
                message = StreamUtils.join(cvException.getConstraintViolations(), ConstraintViolation::getMessage, ", ");
            }
            failureMsg.append(msg).append(message);
            log.error(msg, e);
        }
    }

    void validateUser(SysUserBo user) {
        ValidatorUtils.validate(user);
    }

    /**
     * 解析Excel中的部门编号列，支持部门ID或当前租户下的部门名称。
     *
     * @param deptIdOrName 部门ID或部门名称
     * @return 部门ID
     */
    private SysDept resolveDept(String deptIdOrName) {
        String value = StrUtil.trim(deptIdOrName);
        if (StrUtil.isBlank(value)) {
            return null;
        }

        boolean isDeptId = NumberUtil.isLong(value);
        Long deptId = isDeptId ? Long.valueOf(value) : null;
        List<SysDept> departments = deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
            .eq(isDeptId, SysDept::getDeptId, deptId)
            .eq(!isDeptId, SysDept::getDeptName, value));
        if (CollUtil.isEmpty(departments)) {
            throw new ServiceException("部门不存在：" + value);
        }
        if (departments.size() > 1) {
            throw new ServiceException("部门名称重复，请使用部门编号：" + value);
        }
        return departments.get(0);
    }

    /**
     * 按所属部门和完整岗位名称解析岗位，避免同名岗位跨部门误关联。
     *
     * @param postName 岗位名称
     * @param dept 当前部门
     * @return 岗位ID数组
     */
    private Long[] resolvePostIds(String postName, SysDept dept) {
        String value = StrUtil.trim(postName);
        if (StrUtil.isBlank(value)) {
            return null;
        }
        if (ObjectUtil.isNull(dept)) {
            throw new ServiceException("岗位已填写时部门不能为空：" + value);
        }

        List<Long> deptIds = DeptHierarchyUtils.currentAndAncestors(dept);
        List<SysPost> posts = postMapper.selectList(new LambdaQueryWrapper<SysPost>()
            .in(SysPost::getDeptId, deptIds)
            .eq(SysPost::getPostName, value)
            .eq(SysPost::getStatus, SystemConstants.NORMAL));
        if (CollUtil.isEmpty(posts)) {
            throw new ServiceException("当前部门及上级部门中不存在正常状态的岗位：" + value);
        }
        for (Long deptId : deptIds) {
            List<SysPost> matches = posts.stream()
                .filter(post -> ObjectUtil.equal(post.getDeptId(), deptId))
                .toList();
            if (matches.size() > 1) {
                throw new ServiceException("同一部门下存在重复岗位，请先检查岗位编排：" + value);
            }
            if (!matches.isEmpty()) {
                return new Long[]{matches.get(0).getPostId()};
            }
        }
        throw new ServiceException("当前部门及上级部门中不存在正常状态的岗位：" + value);
    }

    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {

    }

    @Override
    public ExcelResult<SysUserImportVo> getExcelResult() {
        return new ExcelResult<>() {

            @Override
            public String getAnalysis() {
                if (successNum == 0 && failureNum == 0) {
                    throw new ServiceException("没有可导入的数据，请填写用户导入模板后重试");
                }
                String counts = "成功 " + successNum + " 条，失败 " + failureNum + " 条。";
                if (successNum == 0) {
                    throw new ServiceException("导入失败：" + counts + failureMsg);
                }
                return (failureNum > 0 ? "部分导入成功：" : "全部导入成功：")
                    + counts + successMsg + failureMsg;
            }

            @Override
            public List<SysUserImportVo> getList() {
                return null;
            }

            @Override
            public List<String> getErrorList() {
                return null;
            }
        };
    }
}
