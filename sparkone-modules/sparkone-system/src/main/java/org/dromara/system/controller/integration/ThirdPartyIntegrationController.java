package org.dromara.system.controller.integration;

import cn.dev33.satoken.annotation.SaIgnore;
import cn.dev33.satoken.exception.NotLoginException;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.domain.model.LoginUser;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.web.core.BaseController;
import org.dromara.system.domain.vo.SysUserVo;
import org.dromara.system.service.ISysUserService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 第三方系统集成接口
 *
 * @author SparkOne
 */
@Slf4j
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/integration")
public class ThirdPartyIntegrationController extends BaseController {

    private final ISysUserService userService;

    /**
     * 验证Token有效性
     *
     * @param token 访问令牌
     * @return 验证结果
     */
    @SaIgnore
    @GetMapping("/token/verify")
    public R<LoginUser> verifyToken(@RequestParam String token) {
        try {
            if (StrUtil.isBlank(token)) {
                return R.fail("Token不能为空");
            }

            // 根据token获取登录用户信息
            LoginUser loginUser = LoginHelper.getLoginUser(token);
            if (ObjectUtil.isNull(loginUser)) {
                return R.fail("Token无效或已过期");
            }

            // 验证用户是否存在且状态正常
            SysUserVo user = userService.selectUserById(loginUser.getUserId());
            if (ObjectUtil.isNull(user)) {
                return R.fail("用户不存在");
            }

            if (!"0".equals(user.getStatus())) {
                return R.fail("用户已被禁用");
            }

            log.info("Token验证成功，用户ID: {}, 用户名: {}", loginUser.getUserId(), loginUser.getUsername());
            return R.ok("Token验证成功", loginUser);

        } catch (NotLoginException e) {
            log.warn("Token验证失败: {}", e.getMessage());
            return R.fail("Token无效或已过期");
        } catch (Exception e) {
            log.error("Token验证异常", e);
            return R.fail("Token验证失败");
        }
    }

    /**
     * 根据Token获取用户信息
     *
     * @param token 访问令牌
     * @return 用户信息
     */
    @SaIgnore
    @GetMapping("/user/info")
    public R<SysUserVo> getUserInfo(@RequestParam String token) {
        try {
            if (StrUtil.isBlank(token)) {
                return R.fail("Token不能为空");
            }

            // 根据token获取登录用户信息
            LoginUser loginUser = LoginHelper.getLoginUser(token);
            if (ObjectUtil.isNull(loginUser)) {
                return R.fail("Token无效或已过期");
            }

            // 获取完整的用户信息
            SysUserVo user = userService.selectUserById(loginUser.getUserId());
            if (ObjectUtil.isNull(user)) {
                return R.fail("用户不存在");
            }

            if (!"0".equals(user.getStatus())) {
                return R.fail("用户已被禁用");
            }

            // 清除敏感信息
            user.setPassword(null);

            log.info("获取用户信息成功，用户ID: {}, 用户名: {}", user.getUserId(), user.getUserName());
            return R.ok("获取用户信息成功", user);

        } catch (NotLoginException e) {
            log.warn("获取用户信息失败: {}", e.getMessage());
            return R.fail("Token无效或已过期");
        } catch (Exception e) {
            log.error("获取用户信息异常", e);
            return R.fail("获取用户信息失败");
        }
    }

    /**
     * 根据Token获取用户基本信息（简化版）
     *
     * @param token 访问令牌
     * @return 用户基本信息
     */
//    @SaIgnore
//    @GetMapping("/user/basic")
//    public R<Object> getUserBasicInfo(@RequestParam String token) {
//        try {
//            if (StrUtil.isBlank(token)) {
//                return R.fail("Token不能为空");
//            }
//
//            // 根据token获取登录用户信息
//            LoginUser loginUser = LoginHelper.getLoginUser(token);
//            if (ObjectUtil.isNull(loginUser)) {
//                return R.fail("Token无效或已过期");
//            }
//
//            // 验证用户是否存在且状态正常
//            SysUserVo user = userService.selectUserById(loginUser.getUserId());
//            if (ObjectUtil.isNull(user)) {
//                return R.fail("用户不存在");
//            }
//
//            if (!"0".equals(user.getStatus())) {
//                return R.fail("用户已被禁用");
//            }
//
//            // 构建基本用户信息
//            Object basicInfo = new Object() {
//                public final Long userId = user.getUserId();
//                public final String userName = user.getUserName();
//                public final String nickName = user.getNickName();
//                public final String email = user.getEmail();
//                public final String phonenumber = user.getPhonenumber();
//                public final String deptName = user.getDept() != null ? user.getDept().getDeptName() : null;
//                public final Long deptId = user.getDeptId();
//                public final String tenantId = loginUser.getTenantId();
//            };
//
//            log.info("获取用户基本信息成功，用户ID: {}, 用户名: {}", user.getUserId(), user.getUserName());
//            return R.ok("获取用户基本信息成功", basicInfo);
//
//        } catch (NotLoginException e) {
//            log.warn("获取用户基本信息失败: {}", e.getMessage());
//            return R.fail("Token无效或已过期");
//        } catch (Exception e) {
//            log.error("获取用户基本信息异常", e);
//            return R.fail("获取用户基本信息失败");
//        }
//    }
}
