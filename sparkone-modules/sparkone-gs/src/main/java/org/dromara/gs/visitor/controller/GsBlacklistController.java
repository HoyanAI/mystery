package org.dromara.gs.visitor.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.visitor.domain.bo.GsBlacklistBo;
import org.dromara.gs.visitor.domain.bo.GsVisitorRejectBo;
import org.dromara.gs.visitor.domain.vo.GsBlacklistVo;
import org.dromara.gs.visitor.service.IGsBlacklistService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 平台黑名单（后台）。平台级数据，员工切换租户后看到的相同
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/blacklist")
public class GsBlacklistController extends BaseController {

    private final IGsBlacklistService blacklistService;

    /**
     * 黑名单分页列表
     */
    @SaCheckPermission("gs:blacklist:list")
    @GetMapping("/list")
    public TableDataInfo<GsBlacklistVo> list(GsBlacklistBo bo, PageQuery pageQuery) {
        return blacklistService.selectPage(bo, pageQuery);
    }

    /**
     * 拉黑：传 visitorId 按访问员拉黑，或传 idCard 直接按身份证号拉黑
     */
    @SaCheckPermission("gs:blacklist:add")
    @Log(title = "平台黑名单", businessType = BusinessType.INSERT, excludeParamNames = {"idCard"})
    @PostMapping
    public R<Void> add(@Validated(GsBlacklistBo.Add.class) @RequestBody GsBlacklistBo bo) {
        blacklistService.add(bo);
        return R.ok();
    }

    /**
     * 解除拉黑，必须填写原因
     *
     * @param blacklistId 黑名单编号
     */
    @SaCheckPermission("gs:blacklist:remove")
    @Log(title = "平台黑名单", businessType = BusinessType.UPDATE)
    @PostMapping("/{blacklistId}/release")
    public R<Void> release(@PathVariable Long blacklistId, @Validated @RequestBody GsVisitorRejectBo bo) {
        blacklistService.release(blacklistId, bo.getReason());
        return R.ok();
    }
}
