package org.dromara.gs.round.importer;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HtmlUtil;
import cn.idev.excel.context.AnalysisContext;
import cn.idev.excel.event.AnalysisEventListener;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.store.domain.GsStore;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 当轮名单导入：先读完全部行，再逐行校验（编码必填、文件内不重复、能匹配到启用的门店、基准价合法），
 * 本监听器不写库；有任何错误行时调用方整批不写入。
 *
 * @author jin
 */
public class GsRoundStoreImportListener extends AnalysisEventListener<GsRoundStoreImportVo> {

    /** 单次导入的行数上限 */
    public static final int MAX_ROWS = 5000;
    public static final BigDecimal MAX_PRICE = new BigDecimal("1000000");

    /** 校验通过的行 */
    public record Row(Long storeId, String storeCode, BigDecimal basePrice) {
    }

    /** 错误行：行号、门店编码（可能为空）、原因 */
    public record RowError(int rowNum, String storeCode, String message) {
    }

    private final Function<Collection<String>, Map<String, GsStore>> storeLookup;
    private final List<Object[]> buffer = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<RowError> errors = new ArrayList<>();
    private int readCount;

    /**
     * @param storeLookup 按编码批量查询当前租户启用的门店，返回 编码 到 门店
     */
    public GsRoundStoreImportListener(Function<Collection<String>, Map<String, GsStore>> storeLookup) {
        this.storeLookup = storeLookup;
    }

    @Override
    public void invoke(GsRoundStoreImportVo vo, AnalysisContext context) {
        if (buffer.size() >= MAX_ROWS) {
            throw new ServiceException("导入行数不能超过 " + MAX_ROWS + " 行，请分批导入");
        }
        buffer.add(new Object[]{vo, rowNo(context)});
    }

    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {
        Set<String> codes = new LinkedHashSet<>();
        for (Object[] item : buffer) {
            String code = StrUtil.trim(((GsRoundStoreImportVo) item[0]).getStoreCode());
            if (StrUtil.isNotBlank(code)) {
                codes.add(code);
            }
        }
        Map<String, GsStore> stores = codes.isEmpty() ? Map.of() : storeLookup.apply(codes);
        Set<String> seen = new HashSet<>();
        for (Object[] item : buffer) {
            GsRoundStoreImportVo vo = (GsRoundStoreImportVo) item[0];
            int rowNo = (Integer) item[1];
            String code = StrUtil.trim(vo.getStoreCode());
            if (StrUtil.isBlank(code)) {
                errors.add(new RowError(rowNo, null, "门店编码不能为空"));
                continue;
            }
            String label = HtmlUtil.cleanHtmlTag(code);
            if (code.length() > 64) {
                errors.add(new RowError(rowNo, label, "门店编码过长"));
                continue;
            }
            if (!seen.add(code)) {
                errors.add(new RowError(rowNo, label, "门店编码在文件内重复"));
                continue;
            }
            GsStore store = stores.get(code);
            BigDecimal price = parsePrice(vo.getBasePrice());
            boolean ok = true;
            if (store == null) {
                errors.add(new RowError(rowNo, label, "匹配不上启用的门店"));
                ok = false;
            }
            if (price == null) {
                errors.add(new RowError(rowNo, label, "基准价不合法（0 到 1000000，最多 2 位小数）"));
                ok = false;
            }
            if (ok) {
                rows.add(new Row(store.getStoreId(), code, price));
            }
        }
        readCount = buffer.size();
        buffer.clear();
    }

    /**
     * 解析基准价，不合法返回 null：非数字、负数、超过 1000000、小数超过 2 位
     */
    public static BigDecimal parsePrice(String text) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        BigDecimal v;
        try {
            v = new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
        if (v.signum() < 0 || v.compareTo(MAX_PRICE) > 0 || v.stripTrailingZeros().scale() > 2) {
            return null;
        }
        return v.setScale(2);
    }

    /** 校验通过的行 */
    public List<Row> getRows() {
        return rows;
    }

    /** 错误行 */
    public List<RowError> getErrors() {
        return errors;
    }

    /** 文件中读到的数据行数 */
    public int totalRows() {
        return readCount;
    }

    private static int rowNo(AnalysisContext context) {
        if (context == null || context.readRowHolder() == null) {
            return 0;
        }
        return context.readRowHolder().getRowIndex() + 1;
    }
}
