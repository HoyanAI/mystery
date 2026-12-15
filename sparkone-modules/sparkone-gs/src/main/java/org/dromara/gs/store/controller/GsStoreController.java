package org.dromara.gs.store.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.groups.Default;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.validate.AddGroup;
import org.dromara.common.core.validate.EditGroup;
import org.dromara.common.excel.utils.ExcelUtil;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.domain.bo.GsStoreStatusBo;
import org.dromara.gs.store.domain.vo.GsStoreImportVo;
import org.dromara.gs.store.domain.vo.GsStoreVo;
import org.dromara.gs.store.service.IGsStoreService;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 门店库（后台）。员工需先切换到品牌租户
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/store")
public class GsStoreController extends BaseController {

    private final IGsStoreService storeService;

    /**
     * 门店分页列表
     */
    @SaCheckPermission("gs:store:list")
    @GetMapping("/list")
    public TableDataInfo<GsStoreVo> list(GsStoreBo bo, PageQuery pageQuery) {
        return storeService.selectPage(bo, pageQuery);
    }

    /**
     * 门店详情
     *
     * @param storeId 门店编号
     */
    @SaCheckPermission("gs:store:query")
    @GetMapping("/{storeId}")
    public R<GsStoreVo> getInfo(@PathVariable Long storeId) {
        return R.ok(storeService.selectById(storeId));
    }

    /**
     * 新增门店
     */
    @SaCheckPermission("gs:store:add")
    @Log(title = "门店库", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Void> add(@Validated({Default.class, AddGroup.class}) @RequestBody GsStoreBo bo) {
        storeService.insert(bo);
        return R.ok();
    }

    /**
     * 修改门店
     */
    @SaCheckPermission("gs:store:edit")
    @Log(title = "门店库", businessType = BusinessType.UPDATE)
    @PutMapping
    public R<Void> edit(@Validated({Default.class, EditGroup.class}) @RequestBody GsStoreBo bo) {
        storeService.update(bo);
        return R.ok();
    }

    /**
     * 删除门店，被用过的只能停用
     *
     * @param storeIds 门店编号串
     */
    @SaCheckPermission("gs:store:remove")
    @Log(title = "门店库", businessType = BusinessType.DELETE)
    @DeleteMapping("/{storeIds}")
    public R<Void> remove(@PathVariable Long[] storeIds) {
        storeService.deleteByIds(List.of(storeIds));
        return R.ok();
    }

    /**
     * 启用停用
     *
     * @param storeId 门店编号
     */
    @SaCheckPermission("gs:store:edit")
    @Log(title = "门店库", businessType = BusinessType.UPDATE)
    @PutMapping("/{storeId}/status")
    public R<Void> changeStatus(@PathVariable Long storeId, @Validated @RequestBody GsStoreStatusBo bo) {
        storeService.updateStatus(storeId, bo.getStatus());
        return R.ok();
    }

    /**
     * 导入门店
     *
     * @param file          Excel 文件
     * @param updateSupport 编码已存在时是否更新
     */
    @SaCheckPermission("gs:store:import")
    @Log(title = "门店库", businessType = BusinessType.IMPORT)
    @PostMapping(value = "/importData", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<Void> importData(@RequestPart("file") MultipartFile file, boolean updateSupport) throws IOException {
        if (file.isEmpty()) {
            throw new ServiceException("导入文件不能为空");
        }
        try (InputStream input = file.getInputStream()) {
            return R.ok(storeService.importData(input, updateSupport));
        }
    }

    /**
     * 下载导入模板
     */
    @SaCheckPermission("gs:store:import")
    @PostMapping("/importTemplate")
    public void importTemplate(HttpServletResponse response) {
        ExcelUtil.exportExcel(new ArrayList<>(), "门店导入模板", GsStoreImportVo.class, response);
    }

    /**
     * 导出门店
     */
    @SaCheckPermission("gs:store:export")
    @Log(title = "门店库", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(GsStoreBo bo, HttpServletResponse response) {
        ExcelUtil.exportExcel(storeService.selectList(bo), "门店数据", GsStoreVo.class, response);
    }
}
