package org.dromara.gs.task.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 调价比例规则。全部用 BigDecimal，不经过浮点数。
 * 上调比例 = (新价 - 基准价) ÷ 基准价 × 100；不超过审批比例直接生效，超过进审批；下调或不变直接生效。
 *
 * @author jin
 */
public final class GsPriceRule {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private GsPriceRule() {
    }

    /**
     * 是否需要审批。基准价为 0 时，只要新价大于 0 就视为超过比例
     *
     * @param base           基准价
     * @param newPrice       新价
     * @param approvalRatio  审批比例（百分比），上调比例严格大于它才需要审批
     */
    public static boolean needApproval(BigDecimal base, BigDecimal newPrice, BigDecimal approvalRatio) {
        if (newPrice.compareTo(base) <= 0) {
            return false;
        }
        if (base.signum() == 0) {
            return true;
        }
        // (新价 - 基准价) × 100 > 审批比例 × 基准价，等价于比例比较，但不丢精度
        return newPrice.subtract(base).multiply(HUNDRED).compareTo(approvalRatio.multiply(base)) > 0;
    }

    /**
     * 相对基准价的上调百分比（保留 2 位，四舍五入，下调为负），基准价为 0 时返回 null
     */
    public static BigDecimal ratio(BigDecimal base, BigDecimal newPrice) {
        if (base.signum() == 0) {
            return null;
        }
        return newPrice.subtract(base).multiply(HUNDRED).divide(base, 2, RoundingMode.HALF_UP);
    }
}
