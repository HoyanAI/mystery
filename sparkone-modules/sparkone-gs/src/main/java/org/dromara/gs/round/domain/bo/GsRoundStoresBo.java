package org.dromara.gs.round.domain.bo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 加入门店或修改草稿基准价的入参
 *
 * @author jin
 */
@Data
public class GsRoundStoresBo {

    public static final int MAX_ITEMS = 5000;

    /** 从页面打开名单时的轮次状态，防止发布后在未经确认的情况下增补。 */
    private String expectedRoundStatus;

    /** 门店及基准价 */
    @NotEmpty(message = "请选择门店")
    @Size(max = MAX_ITEMS, message = "单次最多操作 5000 家门店")
    private List<@NotNull @Valid GsRoundStoreItemBo> items;
}
