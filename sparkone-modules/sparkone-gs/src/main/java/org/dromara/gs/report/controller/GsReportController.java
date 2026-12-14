package org.dromara.gs.report.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.excel.utils.ExcelUtil;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.report.domain.bo.GsReportQueryBo;
import org.dromara.gs.report.domain.vo.GsReportDetailVo;
import org.dromara.gs.report.domain.vo.GsReportRoundVo;
import org.dromara.gs.report.domain.vo.GsReportSummaryExportVo;
import org.dromara.gs.report.domain.vo.GsReportSummaryVo;
import org.dromara.gs.report.domain.vo.GsReportTaskExportVo;
import org.dromara.gs.report.domain.vo.GsReportTaskVo;
import org.dromara.gs.report.domain.vo.GsReportUrlVo;
import org.dromara.gs.report.service.GsReportFileService;
import org.dromara.gs.report.service.GsReportService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标准报告（员工与客户共用）。员工须先切换到品牌租户；客户只看授权门店的已放行任务；访问员不能调用
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/report")
public class GsReportController extends BaseController {

    private final GsReportService reportService;
    private final GsReportFileService fileService;

    /**
     * 有已放行任务的轮次
     */
    @SaCheckPermission("gs:report:list")
    @GetMapping("/rounds")
    public R<List<GsReportRoundVo>> rounds() {
        return R.ok(reportService.rounds());
    }

    /**
     * 已放行任务分页
     */
    @SaCheckPermission("gs:report:list")
    @GetMapping("/tasks")
    public TableDataInfo<GsReportTaskVo> tasks(GsReportQueryBo bo, PageQuery pageQuery) {
        return reportService.tasks(bo, pageQuery);
    }

    /**
     * 单店报告
     *
     * @param taskId    任务编号
     * @param versionNo 报告版本号，不传取最新
     */
    @SaCheckPermission("gs:report:query")
    @GetMapping("/tasks/{taskId}")
    public R<GsReportDetailVo> detail(@PathVariable Long taskId, @RequestParam(required = false) Integer versionNo) {
        return R.ok(reportService.detail(taskId, versionNo));
    }

    /**
     * 附件地址
     *
     * @param id 附件编号
     */
    @SaCheckPermission("gs:report:query")
    @GetMapping("/attachments/{id}/url")
    public R<GsReportUrlVo> attachmentUrl(@PathVariable Long id) {
        return R.ok(reportService.attachmentUrl(id));
    }

    /**
     * 上传报告的文件地址（客户只能取已发布报告的当前版本）
     *
     * @param fileId    报告文件编号
     * @param versionNo 版本号，员工可指定，不传取当前版本
     */
    @SaCheckPermission("gs:report:query")
    @GetMapping("/files/{fileId}/url")
    public R<GsReportUrlVo> fileUrl(@PathVariable Long fileId, @RequestParam(required = false) Integer versionNo) {
        return R.ok(fileService.url(fileId, versionNo));
    }

    /**
     * 全国汇总
     *
     * @param roundId   轮次
     * @param dimension national、region、subRegion、store
     */
    @SaCheckPermission("gs:report:list")
    @GetMapping("/summary")
    public R<GsReportSummaryVo> summary(@RequestParam Long roundId, @RequestParam(defaultValue = "national") String dimension) {
        return R.ok(reportService.summary(roundId, dimension));
    }

    /**
     * 导出汇总 Excel
     */
    @SaCheckPermission("gs:report:export")
    @Log(title = "报告汇总", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(@RequestParam Long roundId, @RequestParam(defaultValue = "national") String dimension,
                       HttpServletResponse response) {
        ExcelUtil.exportExcel(reportService.summaryExport(roundId, dimension), "报告汇总", GsReportSummaryExportVo.class, response);
    }

    /**
     * 导出单店明细 Excel
     */
    @SaCheckPermission("gs:report:export")
    @Log(title = "报告明细", businessType = BusinessType.EXPORT)
    @PostMapping("/export-tasks")
    public void exportTasks(@RequestParam Long roundId, HttpServletResponse response) {
        ExcelUtil.exportExcel(reportService.taskExport(roundId), "单店明细", GsReportTaskExportVo.class, response);
    }
}
