package org.dromara.gs.config.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.config.domain.bo.GsConfigBo;
import org.dromara.gs.config.domain.vo.GsConfigVo;
import org.dromara.gs.config.service.IGsConfigService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 神访租户配置（后台）。员工需先切换到品牌租户
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/config")
public class GsConfigController extends BaseController {

    private final IGsConfigService configService;

    /**
     * 查询当前租户配置，没有记录时返回默认值
     */
    @SaCheckPermission("gs:config:query")
    @GetMapping
    public R<GsConfigVo> get() {
        return R.ok(configService.get());
    }

    /**
     * 保存配置，只影响之后发布的轮次
     */
    @SaCheckPermission("gs:config:edit")
    @Log(title = "执行配置", businessType = BusinessType.UPDATE)
    @PutMapping
    public R<Void> save(@Validated @RequestBody GsConfigBo bo) {
        configService.save(bo);
        return R.ok();
    }
}
