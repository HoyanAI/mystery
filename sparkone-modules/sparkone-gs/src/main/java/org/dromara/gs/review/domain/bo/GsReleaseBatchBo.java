package org.dromara.gs.review.domain.bo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 批量放行：按轮次
 *
 * @author jin
 */
@Data
public class GsReleaseBatchBo {

    @NotNull(message = "轮次不能为空")
    private Long roundId;
}
