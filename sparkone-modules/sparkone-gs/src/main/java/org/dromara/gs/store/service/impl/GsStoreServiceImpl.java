package org.dromara.gs.store.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.idev.excel.exception.ExcelAnalysisException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.MapstructUtils;
import org.dromara.common.excel.core.ExcelResult;
import org.dromara.common.excel.utils.ExcelUtil;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.common.GsStoreScope;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.customer.domain.GsCustomerStore;
import org.dromara.gs.customer.mapper.GsCustomerStoreMapper;
import org.dromara.gs.store.domain.GsStore;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.domain.vo.GsStoreImportVo;
import org.dromara.gs.store.domain.vo.GsStoreVo;
import org.dromara.gs.store.listener.GsStoreImportListener;
import org.dromara.gs.store.mapper.GsStoreMapper;
import org.dromara.gs.store.service.GsStoreUsageChecker;
import org.dromara.gs.store.service.IGsStoreService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 门店服务。gs_store 是租户级表，这里不写 tenant_id 条件
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsStoreServiceImpl implements IGsStoreService {

    private final GsStoreMapper baseMapper;
    private final GsCustomerStoreMapper customerStoreMapper;
    /**
     * 用 ObjectProvider 取使用情况检查：getIfUnique 在存在多个候选时会考虑 @Primary，
     * 仍取不到（没有或有歧义）时回退到按顺序的第一个，比直接注入更稳，不会因 B7 的实现与默认实现并存而启动失败
     */
    private final ObjectProvider<GsStoreUsageChecker> usageCheckerProvider;

    @Override
    public TableDataInfo<GsStoreVo> selectPage(GsStoreBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        Page<GsStoreVo> page = baseMapper.selectVoPage(pageQuery.build(), buildQueryWrapper(bo));
        return TableDataInfo.build(page);
    }

    @Override
    public List<GsStoreVo> selectList(GsStoreBo bo) {
        GsTenantGuard.requireBrandTenant();
        return baseMapper.selectVoList(buildQueryWrapper(bo));
    }

    @Override
    public GsStoreVo selectById(Long storeId) {
        GsTenantGuard.requireBrandTenant();
        GsStoreVo vo = baseMapper.selectVoById(storeId);
        if (vo == null) {
            throw new ServiceException("门店不存在");
        }
        return vo;
    }

    @Override
    public void insert(GsStoreBo bo) {
        GsTenantGuard.requireBrandTenant();
        String code = bo.getStoreCode().trim();
        checkCodeUnique(code, null);
        GsStore store = MapstructUtils.convert(bo, GsStore.class);
        store.setStoreId(null);
        store.setStoreCode(code);
        if (StrUtil.isBlank(store.getStatus())) {
            store.setStatus("0");
        }
        try {
            baseMapper.insert(store);
        } catch (DuplicateKeyException e) {
            throw new ServiceException("门店编码已存在：" + code);
        }
    }

    @Override
    public void update(GsStoreBo bo) {
        GsTenantGuard.requireBrandTenant();
        if (bo.getStoreId() == null || baseMapper.selectById(bo.getStoreId()) == null) {
            throw new ServiceException("门店不存在");
        }
        String code = bo.getStoreCode().trim();
        checkCodeUnique(code, bo.getStoreId());
        GsStore store = MapstructUtils.convert(bo, GsStore.class);
        store.setStoreCode(code);
        if (StrUtil.isBlank(store.getStatus())) {
            // 空白状态不更新
            store.setStatus(null);
        }
        try {
            baseMapper.updateById(store);
        } catch (DuplicateKeyException e) {
            throw new ServiceException("门店编码已存在：" + code);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByIds(Collection<Long> storeIds) {
        GsTenantGuard.requireBrandTenant();
        if (CollUtil.isEmpty(storeIds)) {
            throw new ServiceException("请选择要删除的门店");
        }
        Set<Long> ids = new java.util.HashSet<>(storeIds);
        if (baseMapper.selectCount(new LambdaQueryWrapper<GsStore>().in(GsStore::getStoreId, ids)) != ids.size()) {
            throw new ServiceException("门店不存在");
        }
        GsStoreUsageChecker usageChecker = usageCheckerProvider.getIfUnique(() -> usageCheckerProvider.orderedStream().findFirst().orElseThrow());
        if (usageChecker.isUsed(ids)) {
            throw new ServiceException("所选门店已被轮次使用，不能删除，请改为停用");
        }
        baseMapper.deleteByIds(ids);
        // 门店删除后，客户账号对它的授权一并清掉
        customerStoreMapper.delete(new LambdaQueryWrapper<GsCustomerStore>().in(GsCustomerStore::getStoreId, ids));
    }

    @Override
    public void updateStatus(Long storeId, String status) {
        GsTenantGuard.requireBrandTenant();
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new ServiceException("状态取值不正确");
        }
        if (baseMapper.selectById(storeId) == null) {
            throw new ServiceException("门店不存在");
        }
        baseMapper.update(null, new LambdaUpdateWrapper<GsStore>()
            .eq(GsStore::getStoreId, storeId).set(GsStore::getStatus, status));
    }

    @Override
    public String importData(InputStream input, boolean updateSupport) {
        GsTenantGuard.requireBrandTenant();
        try (InputStream in = FileMagic.prepareToCheckMagic(input)) {
            FileMagic format = FileMagic.valueOf(in);
            if (format != FileMagic.OLE2 && format != FileMagic.OOXML) {
                throw new ServiceException("请上传有效的xls或xlsx工作簿");
            }
            ExcelResult<GsStoreImportVo> result = ExcelUtil.importExcel(in, GsStoreImportVo.class,
                new GsStoreImportListener(baseMapper, updateSupport));
            return result.getAnalysis();
        } catch (ExcelAnalysisException e) {
            if (e.getCause() instanceof ServiceException se) {
                throw se;
            }
            throw new ServiceException("Excel文件无法解析，请检查文件是否完整并使用门店导入模板");
        } catch (IOException e) {
            throw new ServiceException("读取导入文件失败");
        }
    }

    @Override
    public List<GsStoreVo> selectPortalStores() {
        // 员工返回 null（不限）；客户返回授权集合；访问员在这里报错
        Set<Long> scope = GsStoreScope.currentStoreIds();
        if (scope != null && scope.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<GsStore> wrapper = new LambdaQueryWrapper<GsStore>()
            .eq(GsStore::getStatus, "0")
            .in(scope != null, GsStore::getStoreId, scope)
            .orderByAsc(GsStore::getStoreCode);
        return baseMapper.selectVoList(wrapper);
    }

    private void checkCodeUnique(String code, Long excludeId) {
        boolean exists = baseMapper.exists(new LambdaQueryWrapper<GsStore>()
            .eq(GsStore::getStoreCode, code)
            .ne(excludeId != null, GsStore::getStoreId, excludeId));
        if (exists) {
            throw new ServiceException("门店编码已存在：" + code);
        }
    }

    private LambdaQueryWrapper<GsStore> buildQueryWrapper(GsStoreBo bo) {
        LambdaQueryWrapper<GsStore> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StrUtil.isNotBlank(bo.getStoreCode()), GsStore::getStoreCode, bo.getStoreCode())
            .like(StrUtil.isNotBlank(bo.getStoreName()), GsStore::getStoreName, bo.getStoreName())
            .eq(StrUtil.isNotBlank(bo.getCity()), GsStore::getCity, bo.getCity())
            .eq(StrUtil.isNotBlank(bo.getRegion()), GsStore::getRegion, bo.getRegion())
            .eq(StrUtil.isNotBlank(bo.getSubRegion()), GsStore::getSubRegion, bo.getSubRegion())
            .eq(StrUtil.isNotBlank(bo.getStatus()), GsStore::getStatus, bo.getStatus())
            .orderByDesc(GsStore::getCreateTime).orderByAsc(GsStore::getStoreId);
        return wrapper;
    }
}
