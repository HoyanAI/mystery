package org.dromara.gs.round.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.excel.utils.ExcelUtil;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.exam.domain.vo.GsExamOptionVo;
import org.dromara.gs.round.domain.bo.GsRoundBo;
import org.dromara.gs.round.domain.bo.GsRoundExamBo;
import org.dromara.gs.round.domain.bo.GsRoundStoresBo;
import org.dromara.gs.round.domain.vo.GsRoundImportVo;
import org.dromara.gs.round.domain.vo.GsRoundProjectOptionVo;
import org.dromara.gs.round.domain.vo.GsRoundPublishVo;
import org.dromara.gs.round.domain.vo.GsRoundStoreVo;
import org.dromara.gs.round.domain.vo.GsRoundVo;
import org.dromara.gs.round.importer.GsRoundStoreImportVo;
import org.dromara.gs.round.service.IGsRoundService;
import org.dromara.gs.round.service.GsRoundOptionsService;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.domain.vo.GsStoreVo;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 轮次（后台）。员工需先切换到品牌租户
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/round")
public class GsRoundController extends BaseController {

    private final IGsRoundService roundService;
    private final GsRoundOptionsService optionsService;

    /**
     * 轮次分页列表（按项目、名称、状态）
     */
    @SaCheckPermission("gs:round:list")
    @GetMapping("/list")
    public TableDataInfo<GsRoundVo> list(GsRoundBo bo, PageQuery pageQuery) {
        return roundService.selectPage(bo, pageQuery);
    }

    /** 轮次列表只筛选已关联到轮次的项目。 */
    @SaCheckPermission("gs:round:list")
    @GetMapping("/project-options")
    public TableDataInfo<GsRoundProjectOptionVo> projectOptions(@RequestParam(required = false) String keyword, PageQuery pageQuery) {
        return optionsService.projects(keyword, true, pageQuery);
    }

    /** 轮次新增和编辑需要能选尚未建轮的项目。 */
    @SaCheckPermission(value = {"gs:round:add", "gs:round:edit"}, mode = SaMode.OR)
    @GetMapping("/form-project-options")
    public TableDataInfo<GsRoundProjectOptionVo> formProjectOptions(@RequestParam(required = false) String keyword, PageQuery pageQuery) {
        return optionsService.projects(keyword, false, pageQuery);
    }

    /**
     * 轮次详情
     *
     * @param roundId 轮次编号
     */
    @SaCheckPermission("gs:round:query")
    @GetMapping("/{roundId}")
    public R<GsRoundVo> getInfo(@PathVariable Long roundId) {
        return R.ok(roundService.selectById(roundId));
    }

    /**
     * 新建草稿轮次，data 为轮次编号
     */
    @SaCheckPermission("gs:round:add")
    @Log(title = "轮次", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Long> add(@Validated @RequestBody GsRoundBo bo) {
        return R.ok(roundService.insert(bo));
    }

    /**
     * 修改轮次，仅草稿
     */
    @SaCheckPermission("gs:round:edit")
    @Log(title = "轮次", businessType = BusinessType.UPDATE)
    @PutMapping
    public R<Void> edit(@Validated @RequestBody GsRoundBo bo) {
        roundService.update(bo);
        return R.ok();
    }

    /**
     * 删除轮次，仅草稿
     *
     * @param roundIds 轮次编号串
     */
    @SaCheckPermission("gs:round:remove")
    @Log(title = "轮次", businessType = BusinessType.DELETE)
    @DeleteMapping("/{roundIds}")
    public R<Void> remove(@PathVariable Long[] roundIds) {
        for (Long id : roundIds) {
            roundService.delete(id);
        }
        return R.ok();
    }

    /**
     * 当轮名单
     *
     * @param roundId 轮次编号
     */
    @SaCheckPermission("gs:round:query")
    @GetMapping("/{roundId}/stores")
    public R<List<GsRoundStoreVo>> stores(@PathVariable Long roundId) {
        return R.ok(roundService.listStores(roundId));
    }

    /** 查询可加入本轮的启用门店。 */
    @SaCheckPermission("gs:round:edit")
    @GetMapping("/{roundId}/store-candidates")
    public TableDataInfo<GsStoreVo> storeCandidates(@PathVariable Long roundId, GsStoreBo filters,
                                                  PageQuery pageQuery, @RequestParam(defaultValue = "false") boolean all) {
        return roundService.listStoreCandidates(roundId, filters, pageQuery, all);
    }

    /**
     * 手工加入名单；执行中的轮次为增补，直接生成任务
     *
     * @param roundId 轮次编号
     */
    @SaCheckPermission("gs:round:edit")
    @Log(title = "轮次名单", businessType = BusinessType.INSERT)
    @PostMapping("/{roundId}/stores")
    public R<Void> addStores(@PathVariable Long roundId, @Validated @RequestBody GsRoundStoresBo bo) {
        roundService.addStores(roundId, bo);
        return R.ok();
    }

    /** 修改当前草稿轮次内指定门店的基准价。 */
    @SaCheckPermission("gs:round:edit")
    @Log(title = "轮次名单基准价", businessType = BusinessType.UPDATE)
    @PutMapping("/{roundId}/stores/prices")
    public R<Void> updateStorePrices(@PathVariable Long roundId, @Validated @RequestBody GsRoundStoresBo bo) {
        roundService.updateStorePrices(roundId, bo);
        return R.ok();
    }

    /**
     * 从名单删除，仅草稿
     *
     * @param roundId 轮次编号
     * @param ids     名单行编号串
     */
    @SaCheckPermission("gs:round:edit")
    @Log(title = "轮次名单", businessType = BusinessType.DELETE)
    @DeleteMapping("/{roundId}/stores/{ids}")
    public R<Void> removeStores(@PathVariable Long roundId, @PathVariable Long[] ids) {
        roundService.deleteStores(roundId, List.of(ids));
        return R.ok();
    }

    /**
     * 导入名单（Excel 两列：门店编码、基准价），仅草稿。有任何错误行整批不写入
     *
     * @param roundId 轮次编号
     * @param file    Excel 文件
     * @param mode    replace 覆盖或 append 追加
     */
    @SaCheckPermission("gs:round:edit")
    @Log(title = "轮次名单", businessType = BusinessType.IMPORT)
    @PostMapping(value = "/{roundId}/stores/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<GsRoundImportVo> importStores(@PathVariable Long roundId, @RequestPart("file") MultipartFile file,
                                           @RequestParam("mode") String mode) throws IOException {
        if (file.isEmpty()) {
            throw new ServiceException("导入文件不能为空");
        }
        try (InputStream input = file.getInputStream()) {
            GsRoundImportVo result = roundService.importStores(roundId, input, mode);
            if (result.failCount() > 0) {
                // 整批未写入：msg 是概述，data 带逐行错误
                return R.fail("导入失败：共 " + result.failCount() + " 处问题，整批未写入", result);
            }
            return R.ok(result);
        }
    }

    /**
     * 下载名单导入模板
     */
    @SaCheckPermission("gs:round:edit")
    @PostMapping("/importTemplate")
    public void importTemplate(HttpServletResponse response) {
        ExcelUtil.exportExcel(new ArrayList<>(), "名单导入模板", GsRoundStoreImportVo.class, response);
    }

    /**
     * 发布轮次：复制配置、按名单生成任务
     *
     * @param roundId 轮次编号
     */
    @SaCheckPermission("gs:round:publish")
    @Log(title = "轮次", businessType = BusinessType.UPDATE)
    @PostMapping("/{roundId}/publish")
    public R<GsRoundPublishVo> publish(@PathVariable Long roundId) {
        return R.ok(roundService.publish(roundId));
    }

    /**
     * 进入收尾：执行中 到 收尾中
     *
     * @param roundId 轮次编号
     */
    @SaCheckPermission("gs:round:status")
    @Log(title = "轮次", businessType = BusinessType.UPDATE)
    @PutMapping("/{roundId}/closing")
    public R<Void> closing(@PathVariable Long roundId) {
        roundService.closing(roundId);
        return R.ok();
    }

    /**
     * 完结：收尾中 到 已完结，要求全部任务已放行或已取消
     *
     * @param roundId 轮次编号
     */
    @SaCheckPermission("gs:round:status")
    @Log(title = "轮次", businessType = BusinessType.UPDATE)
    @PutMapping("/{roundId}/finish")
    public R<Void> finish(@PathVariable Long roundId) {
        roundService.finish(roundId);
        return R.ok();
    }

    /**
     * 项目下可选的考试试卷版本
     */
    @SaCheckPermission(value = {"gs:round:add", "gs:round:edit"}, mode = SaMode.OR)
    @GetMapping("/exam-options")
    public R<List<GsExamOptionVo>> examOptions(@RequestParam Long projectId) {
        return R.ok(roundService.examOptions(projectId));
    }

    /**
     * 更换执行中或收尾中轮次的考试试卷版本
     *
     * @param roundId 轮次编号
     */
    @SaCheckPermission("gs:round:edit")
    @Log(title = "轮次考试", businessType = BusinessType.UPDATE)
    @PutMapping("/{roundId}/exam")
    public R<Void> changeExam(@PathVariable Long roundId, @RequestBody GsRoundExamBo bo) {
        roundService.changeExam(roundId, bo.getExamVersionId());
        return R.ok();
    }
}
