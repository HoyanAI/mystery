package org.dromara.gs.settlement;

import org.dromara.common.core.exception.ServiceException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 结算的纯规则：补偿校验、批次汇总、批次号。不依赖 Spring 与数据库，金额一律用 BigDecimal 精确到分
 *
 * @author jin
 */
public final class GsSettlementRules {

    /** 任务结算 */
    public static final String KIND_TASK = "task";
    /** 手工补偿 */
    public static final String KIND_COMPENSATION = "compensation";
    /** 待结算 */
    public static final String STATUS_PENDING = "pending";
    /** 已出表 */
    public static final String STATUS_EXPORTED = "exported";

    public static final BigDecimal MAX_COMPENSATION = new BigDecimal("10000");
    public static final int MAX_REASON = 200;
    public static final String NO_PENDING = "没有待结算的条目";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private GsSettlementRules() {
    }

    /** 补偿金额：大于 0、不超过 10000、最多 2 位小数。返回保留 2 位小数的金额 */
    public static BigDecimal checkCompensationAmount(BigDecimal amount) {
        if (amount == null) {
            throw new ServiceException("补偿金额不能为空");
        }
        if (amount.signum() <= 0) {
            throw new ServiceException("补偿金额必须大于 0");
        }
        if (amount.compareTo(MAX_COMPENSATION) > 0) {
            throw new ServiceException("补偿金额不能超过 " + MAX_COMPENSATION.toPlainString());
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new ServiceException("补偿金额最多 2 位小数");
        }
        return amount.setScale(2);
    }

    /** 补偿原因：必填，去首尾空白，不超过 200 字 */
    public static String checkReason(String reason) {
        String t = reason == null ? "" : reason.trim();
        if (t.isEmpty()) {
            throw new ServiceException("补偿原因不能为空");
        }
        if (t.length() > MAX_REASON) {
            throw new ServiceException("补偿原因不能超过 " + MAX_REASON + " 个字符");
        }
        return t;
    }

    /** 承接过任务的访问员，包括当前承接人、任务款归属人及在本任务有答卷的访问员。 */
    public static Set<Long> undertakers(Long currentVisitorId, Collection<Long> taskItemOwners, Collection<Long> sheetOwners) {
        Set<Long> ids = new LinkedHashSet<>();
        if (currentVisitorId != null) {
            ids.add(currentVisitorId);
        }
        ids.addAll(taskItemOwners);
        ids.addAll(sheetOwners);
        return ids;
    }

    /** 参与汇总的一行 */
    public record Line(Long visitorId, String kind, BigDecimal amount) {
    }

    /** 某访问员的汇总 */
    public record VisitorTotal(Long visitorId, int itemCount, BigDecimal taskAmount, BigDecimal compensationAmount,
                               BigDecimal total) {
    }

    /** 批次汇总 */
    public record Summary(int itemCount, int visitorCount, BigDecimal totalAmount, List<VisitorTotal> visitors) {
    }

    /** 按访问员汇总（同一访问员不同单价、补偿都累加），访问员按编号升序；金额保留 2 位小数 */
    public static Summary summarize(List<Line> lines) {
        Map<Long, BigDecimal[]> acc = new TreeMap<>();
        Map<Long, Integer> counts = new TreeMap<>();
        BigDecimal all = BigDecimal.ZERO;
        for (Line l : lines) {
            BigDecimal amount = l.amount() == null ? BigDecimal.ZERO : l.amount();
            BigDecimal[] a = acc.computeIfAbsent(l.visitorId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            if (KIND_COMPENSATION.equals(l.kind())) {
                a[1] = a[1].add(amount);
            } else {
                a[0] = a[0].add(amount);
            }
            counts.merge(l.visitorId(), 1, Integer::sum);
            all = all.add(amount);
        }
        List<VisitorTotal> list = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal[]> e : acc.entrySet()) {
            BigDecimal task = e.getValue()[0].setScale(2);
            BigDecimal comp = e.getValue()[1].setScale(2);
            list.add(new VisitorTotal(e.getKey(), counts.get(e.getKey()), task, comp, task.add(comp)));
        }
        return new Summary(lines.size(), list.size(), all.setScale(2), list);
    }

    /** 批次号前缀：{@code yyyyMMdd-} */
    public static String batchPrefix(LocalDate date) {
        return DAY.format(date) + "-";
    }

    /** 批次号：{@code yyyyMMdd-序号}，序号至少 3 位 */
    public static String batchNo(LocalDate date, int seq) {
        return batchPrefix(date) + String.format("%03d", seq);
    }

    /** 当天下一个序号：取当天最大批次号的序号加一；没有或无法解析时从 1 开始 */
    public static int nextSeq(String lastBatchNo, LocalDate date) {
        String prefix = batchPrefix(date);
        if (lastBatchNo == null || !lastBatchNo.startsWith(prefix)) {
            return 1;
        }
        try {
            return Integer.parseInt(lastBatchNo.substring(prefix.length())) + 1;
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
