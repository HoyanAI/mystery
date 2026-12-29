package org.dromara.gs.settlement.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.utils.file.FileUtils;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;
import org.dromara.gs.settlement.domain.bo.GsBatchBo;
import org.dromara.gs.settlement.domain.bo.GsBatchQueryBo;
import org.dromara.gs.settlement.domain.bo.GsCompensationBo;
import org.dromara.gs.settlement.domain.bo.GsSettlementQueryBo;
import org.dromara.gs.settlement.domain.vo.GsCompensationTaskOptionVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementBatchDetailVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementBatchVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementExportData;
import org.dromara.gs.settlement.domain.vo.GsSettlementItemVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementPendingVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementVisitorOptionVo;
import org.dromara.gs.settlement.service.GsSettlementExcel;
import org.dromara.gs.settlement.service.GsSettlementService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * 结算（员工端）。员工须先切换到品牌租户。查询 gs:settlement:list，补偿新增 add、删除 remove，
 * 生成工资表与下载 export
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/settlement")
public class GsSettlementController extends BaseController {

    private final GsSettlementService settlementService;

    /**
     * 结算条目分页
     */
    @SaCheckPermission("gs:settlement:list")
    @GetMapping("/items")
    public TableDataInfo<GsSettlementItemVo> items(GsSettlementQueryBo bo, PageQuery pageQuery) {
        return settlementService.items(bo, pageQuery);
    }

    /** 按本品牌已有结算条目搜索轮次。 */
    @SaCheckPermission("gs:settlement:list")
    @GetMapping("/items/roundOptions")
    public TableDataInfo<GsRoundOptionVo> itemRoundOptions(@RequestParam(required = false) String keyword, PageQuery pageQuery) {
        return settlementService.itemRoundOptions(keyword, pageQuery);
    }

    /** 按本品牌已有结算条目搜索访问员。 */
    @SaCheckPermission("gs:settlement:list")
    @GetMapping("/items/visitorOptions")
    public TableDataInfo<GsSettlementVisitorOptionVo> itemVisitorOptions(@RequestParam(required = false) Long roundId,
                                                                         @RequestParam(required = false) String keyword,
                                                                         PageQuery pageQuery) {
        return settlementService.itemVisitorOptions(roundId, keyword, pageQuery);
    }

    /** 搜索有可补偿任务的本品牌轮次。 */
    @SaCheckPermission("gs:settlement:add")
    @GetMapping("/compensations/roundOptions")
    public TableDataInfo<GsRoundOptionVo> compensationRoundOptions(@RequestParam(required = false) String keyword, PageQuery pageQuery) {
        return settlementService.compensationRoundOptions(keyword, pageQuery);
    }

    /** 按店码或店名分页搜索指定轮次的可补偿任务。 */
    @SaCheckPermission("gs:settlement:add")
    @GetMapping("/compensations/taskOptions")
    public TableDataInfo<GsCompensationTaskOptionVo> compensationTaskOptions(@RequestParam Long roundId,
                                                                             @RequestParam(required = false) String keyword,
                                                                             PageQuery pageQuery) {
        return settlementService.compensationTaskOptions(roundId, keyword, pageQuery);
    }

    /** 搜索该任务可补偿的访问员。 */
    @SaCheckPermission("gs:settlement:add")
    @GetMapping("/compensations/visitorOptions")
    public TableDataInfo<GsSettlementVisitorOptionVo> compensationVisitorOptions(@RequestParam Long taskId,
                                                                                 @RequestParam(required = false) String keyword,
                                                                                 PageQuery pageQuery) {
        return settlementService.compensationVisitorOptions(taskId, keyword, pageQuery);
    }

    /**
     * 待结算条目的条数、访问员数与金额（生成工资表前确认）
     *
     * @param roundId 轮次，可空
     */
    @SaCheckPermission("gs:settlement:list")
    @GetMapping("/pending")
    public R<GsSettlementPendingVo> pending(@RequestParam(required = false) Long roundId) {
        return R.ok(settlementService.pending(roundId));
    }

    /**
     * 新增手工补偿
     */
    @SaCheckPermission("gs:settlement:add")
    @Log(title = "结算补偿", businessType = BusinessType.INSERT)
    @PostMapping("/compensations")
    public R<GsSettlementItemVo> addCompensation(@Validated @RequestBody GsCompensationBo bo) {
        return R.ok(settlementService.addCompensation(bo));
    }

    /**
     * 删除待结算的补偿条目
     *
     * @param itemId 结算条目编号
     */
    @SaCheckPermission("gs:settlement:remove")
    @Log(title = "结算补偿", businessType = BusinessType.DELETE)
    @DeleteMapping("/compensations/{itemId}")
    public R<Void> removeCompensation(@PathVariable Long itemId) {
        settlementService.removeCompensation(itemId);
        return R.ok();
    }

    /**
     * 生成工资表批次
     */
    @SaCheckPermission("gs:settlement:export")
    @Log(title = "生成工资表", businessType = BusinessType.INSERT)
    @PostMapping("/batches")
    public R<GsSettlementBatchVo> generate(@Validated @RequestBody(required = false) GsBatchBo bo) {
        return R.ok(settlementService.generate(bo == null ? new GsBatchBo() : bo));
    }

    /**
     * 批次分页
     */
    @SaCheckPermission("gs:settlement:list")
    @GetMapping("/batches")
    public TableDataInfo<GsSettlementBatchVo> batches(GsBatchQueryBo bo, PageQuery pageQuery) {
        return settlementService.batches(bo, pageQuery);
    }

    /**
     * 批次详情（含按访问员汇总）
     *
     * @param id 批次编号
     */
    @SaCheckPermission("gs:settlement:list")
    @GetMapping("/batches/{id}")
    public R<GsSettlementBatchDetailVo> batchDetail(@PathVariable Long id) {
        return R.ok(settlementService.batchDetail(id));
    }

    /**
     * 导出批次 Excel（两个工作表：按访问员汇总、明细），可重复下载
     *
     * @param id 批次编号
     */
    @SaCheckPermission("gs:settlement:export")
    @Log(title = "下载工资表", businessType = BusinessType.EXPORT)
    @PostMapping("/batches/{id}/export")
    public void export(@PathVariable Long id, HttpServletResponse response) throws IOException {
        GsSettlementExportData data = settlementService.exportData(id);
        FileUtils.setAttachmentResponseHeader(response, "工资表-" + data.batchNo() + ".xlsx");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;charset=UTF-8");
        ServletOutputStream os = response.getOutputStream();
        GsSettlementExcel.write(data, os);
    }
}
