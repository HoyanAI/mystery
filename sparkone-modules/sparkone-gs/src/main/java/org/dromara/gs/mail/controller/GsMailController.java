package org.dromara.gs.mail.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.mail.domain.bo.GsMailBo;
import org.dromara.gs.mail.domain.vo.GsMailVo;
import org.dromara.gs.mail.service.IGsMailLogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 邮件记录（后台）。员工需先切换到品牌租户
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/mail")
public class GsMailController extends BaseController {

    private final IGsMailLogService mailLogService;

    /**
     * 邮件记录分页（不含正文）
     */
    @SaCheckPermission("gs:mail:list")
    @GetMapping("/list")
    public TableDataInfo<GsMailVo> list(GsMailBo bo, PageQuery pageQuery) {
        return mailLogService.selectPage(bo, pageQuery);
    }
}
