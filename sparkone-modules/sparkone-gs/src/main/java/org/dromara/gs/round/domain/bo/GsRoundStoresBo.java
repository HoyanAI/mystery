package org.dromara.gs.round.domain.bo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 手工加入名单入参
 *
 * @author jin
 */
@Data
public class GsRoundStoresBo {

    /** 门店及基准价 */
    @NotEmpty(message = "请选择门店")
    @Size(max = 5000, message = "单次最多加入 5000 家门店")
    @Valid
    private List<GsRoundStoreItemBo> items;
}
