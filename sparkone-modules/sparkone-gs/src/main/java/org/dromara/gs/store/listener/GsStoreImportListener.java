package org.dromara.gs.store.listener;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HtmlUtil;
import cn.idev.excel.context.AnalysisContext;
import cn.idev.excel.event.AnalysisEventListener;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.excel.core.ExcelListener;
import org.dromara.common.excel.core.ExcelResult;
import org.dromara.gs.store.domain.GsStore;
import org.dromara.gs.store.domain.vo.GsStoreImportVo;
import org.dromara.gs.store.mapper.GsStoreMapper;
import org.springframework.dao.DuplicateKeyException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 门店导入：逐行校验（必填、长度、文件内编码重复），已有编码按 updateSupport 决定更新或报错。
 * 租户条件由框架自动加，调用方需先确认当前是品牌租户。
 *
 * @author jin
 */
@Slf4j
public class GsStoreImportListener extends AnalysisEventListener<GsStoreImportVo> implements ExcelListener<GsStoreImportVo> {

    private final GsStoreMapper storeMapper;
    private final boolean updateSupport;
    private final Set<String> seenCodes = new HashSet<>();
    /** 先缓存再统一处理：超过行数上限时一行都不写入 */
    private final List<Object[]> buffer = new ArrayList<>();

    private int successNum = 0;
    private int failureNum = 0;
    private final StringBuilder successMsg = new StringBuilder();
    private final StringBuilder failureMsg = new StringBuilder();

    public GsStoreImportListener(GsStoreMapper storeMapper, boolean updateSupport) {
        this.storeMapper = storeMapper;
        this.updateSupport = updateSupport;
    }

    /** 单次导入的行数上限 */
    public static final int MAX_ROWS = 5000;

    @Override
    public void invoke(GsStoreImportVo vo, AnalysisContext context) {
        if (buffer.size() >= MAX_ROWS) {
            throw new ServiceException("导入行数不能超过 " + MAX_ROWS + " 行，请分批导入");
        }
        buffer.add(new Object[]{vo, rowNo(context)});
    }

    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {
        for (Object[] item : buffer) {
            handleRow((GsStoreImportVo) item[0], (Integer) item[1]);
        }
        buffer.clear();
    }

    private void handleRow(GsStoreImportVo vo, int rowNo) {
        String code = StrUtil.trim(vo.getStoreCode());
        String label = "第 " + rowNo + " 行 门店编码 " + HtmlUtil.cleanHtmlTag(StrUtil.nullToEmpty(code));
        try {
            validate(vo, code);
            if (!seenCodes.add(code)) {
                throw new ServiceException("门店编码在文件内重复");
            }
            GsStore exist = storeMapper.selectOne(new LambdaQueryWrapper<GsStore>().eq(GsStore::getStoreCode, code), false);
            if (exist == null) {
                GsStore store = new GsStore();
                fill(store, vo, code);
                store.setStatus("0");
                storeMapper.insert(store);
                successNum++;
                successMsg.append("\n").append(successNum).append("、").append(label).append(" 导入成功");
            } else if (updateSupport) {
                storeMapper.update(null, new LambdaUpdateWrapper<GsStore>()
                    .eq(GsStore::getStoreId, exist.getStoreId())
                    .set(GsStore::getStoreName, StrUtil.trim(vo.getStoreName()))
                    .set(GsStore::getProvince, blankToNull(vo.getProvince()))
                    .set(GsStore::getCity, StrUtil.trim(vo.getCity()))
                    .set(GsStore::getRegion, blankToNull(vo.getRegion()))
                    .set(GsStore::getSubRegion, blankToNull(vo.getSubRegion()))
                    .set(GsStore::getAddress, blankToNull(vo.getAddress())));
                successNum++;
                successMsg.append("\n").append(successNum).append("、").append(label).append(" 更新成功");
            } else {
                throw new ServiceException("门店编码已存在");
            }
        } catch (ServiceException e) {
            fail(label, e.getMessage());
        } catch (DuplicateKeyException e) {
            fail(label, "门店编码已存在");
        } catch (Exception e) {
            // 细节只写日志，不返回给用户
            log.error("门店导入失败 {}", label, e);
            fail("第 " + rowNo + " 行", "系统异常，请重试");
        }
    }

    private void fail(String label, String reason) {
        failureNum++;
        failureMsg.append("\n").append(failureNum).append("、").append(label)
            .append(label.contains("门店编码") ? " 导入失败：" : "：").append(reason);
    }

    private static void validate(GsStoreImportVo vo, String code) {
        if (StrUtil.isBlank(code)) {
            throw new ServiceException("门店编码不能为空");
        }
        if (StrUtil.isBlank(vo.getStoreName())) {
            throw new ServiceException("门店名称不能为空");
        }
        if (StrUtil.isBlank(vo.getCity())) {
            throw new ServiceException("城市不能为空");
        }
        checkLength("门店编码", code, 64);
        checkLength("门店名称", vo.getStoreName(), 100);
        checkLength("省份", vo.getProvince(), 50);
        checkLength("城市", vo.getCity(), 50);
        checkLength("大区", vo.getRegion(), 50);
        checkLength("小区", vo.getSubRegion(), 50);
        checkLength("地址", vo.getAddress(), 255);
    }

    private static void checkLength(String name, String value, int max) {
        if (value != null && value.trim().length() > max) {
            throw new ServiceException(name + "长度不能超过" + max + "个字符");
        }
    }

    private static void fill(GsStore store, GsStoreImportVo vo, String code) {
        store.setStoreCode(code);
        store.setStoreName(StrUtil.trim(vo.getStoreName()));
        store.setProvince(blankToNull(vo.getProvince()));
        store.setCity(StrUtil.trim(vo.getCity()));
        store.setRegion(blankToNull(vo.getRegion()));
        store.setSubRegion(blankToNull(vo.getSubRegion()));
        store.setAddress(blankToNull(vo.getAddress()));
    }

    private static String blankToNull(String s) {
        return StrUtil.isBlank(s) ? null : s.trim();
    }

    private static int rowNo(AnalysisContext context) {
        if (context == null || context.readRowHolder() == null) {
            return 0;
        }
        return context.readRowHolder().getRowIndex() + 1;
    }

    @Override
    public ExcelResult<GsStoreImportVo> getExcelResult() {
        return new ExcelResult<>() {
            @Override
            public String getAnalysis() {
                if (successNum == 0 && failureNum == 0) {
                    throw new ServiceException("没有可导入的数据，请填写门店导入模板后重试");
                }
                String counts = "成功 " + successNum + " 条，失败 " + failureNum + " 条。";
                if (successNum == 0) {
                    throw new ServiceException("导入失败：" + counts + failureMsg);
                }
                return (failureNum > 0 ? "部分导入成功：" : "全部导入成功：") + counts + successMsg + failureMsg;
            }

            @Override
            public List<GsStoreImportVo> getList() {
                return null;
            }

            @Override
            public List<String> getErrorList() {
                return null;
            }
        };
    }
}
