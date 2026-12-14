package org.dromara.gs.settlement.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.gs.settlement.domain.vo.GsAppSettlementVo;
import org.dromara.gs.settlement.service.GsAppSettlementService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 访问员端：我的结算
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/settlements")
public class GsAppSettlementController {

    private final GsAppSettlementService settlementService;

    /** 本人在所有租户的结算条目与待结算、已出表合计 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping
    public R<GsAppSettlementVo> mine() {
        return R.ok(settlementService.mine());
    }
}
