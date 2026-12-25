package org.dromara.gs.report.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.gs.appeal.service.GsAppealService;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.report.GsReportFileStatus;
import org.dromara.gs.report.domain.GsReportFile;
import org.dromara.gs.report.domain.GsReportFileVersion;
import org.dromara.gs.report.domain.bo.GsReportQueryBo;
import org.dromara.gs.report.mapper.GsReportFileMapper;
import org.dromara.gs.report.mapper.GsReportFileVersionMapper;
import org.dromara.gs.review.domain.GsReportVersion;
import org.dromara.gs.review.mapper.GsReportVersionMapper;
import org.dromara.gs.review.service.GsReviewData;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 同一家已放行门店有已发布文件，客户与员工查看同一份标准报告。 */
@Tag("dev")
@Tag("prod")
class GsReportFileVisibilityTest {
    private final GsReportAccess access = mock(GsReportAccess.class);
    private final GsReviewData data = mock(GsReviewData.class);
    private final GsTaskMapper tasks = mock(GsTaskMapper.class);
    private final GsReportVersionMapper versions = mock(GsReportVersionMapper.class);
    private final GsReportFileMapper files = mock(GsReportFileMapper.class);
    private final GsReportFileVersionMapper fileVersions = mock(GsReportFileVersionMapper.class);
    private final GsReportService reports = new GsReportService(access, data, tasks, null, versions, files,
        fileVersions, null, null, null, mock(GsAppealService.class));
    private final GsReportFileService downloads = new GsReportFileService(access, files, fileVersions, tasks,
        null, null, mock(PlatformTransactionManager.class));

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsReportVersion.class);
    }

    @BeforeEach
    void releasedReport() {
        GsTask task = new GsTask();
        task.setTaskId(1L);
        task.setStoreId(2L);
        when(access.requireReleasedTask(eq(1L), any())).thenReturn(task);
        when(tasks.selectPage(any(), any())).thenAnswer(call -> {
            Page<GsTask> page = call.getArgument(0);
            return page.setRecords(List.of(task)).setTotal(1);
        });
        GsReportVersion report = new GsReportVersion();
        report.setTaskId(1L);
        report.setVersionId(3L);
        report.setVersionNo(1);
        report.setTotal(BigDecimal.TEN);
        when(versions.selectList(any())).thenReturn(List.of(report));
        when(versions.selectOne(any(), eq(false))).thenReturn(report);
        var schema = QuestionnaireSchemaParser.parse("""
            [{"type":"gsModule","field":"m_1","children":[{"type":"input","field":"q_1","gs":{"kind":"text"}}]}]
            """);
        when(data.version(3L)).thenReturn(new GsReviewData.VersionInfo(3L, schema, null));

        GsReportFile file = new GsReportFile();
        file.setTaskId(1L);
        file.setFileId(4L);
        file.setStatus(GsReportFileStatus.PUBLISHED);
        file.setCurrentVersion(2);
        when(files.selectById(4L)).thenReturn(file);
        when(files.selectMaps(any())).thenReturn(List.of(Map.of("task_id", 1L, "c", 1)));
        when(files.selectList(any())).thenReturn(List.of(file));
        GsReportFileVersion version = new GsReportFileVersion();
        version.setVersionNo(2);
        version.setFileName("门店报告.pdf");
        version.setContentType("application/pdf");
        when(fileVersions.selectOne(any(), eq(false))).thenReturn(version);
    }

    @Test
    void authorizedCustomerSeesContentButCannotReadUploadedFilesEvenById() {
        when(access.scope()).thenReturn(new GsReportAccess.Scope(Set.of(2L), true, true));
        var row = reports.tasks(new GsReportQueryBo(), new PageQuery(10, 1)).getRows().getFirst();
        assertEquals(BigDecimal.TEN, row.getTotal());
        assertNull(row.getPublishedFileCount());
        var detail = reports.detail(1L, null);
        assertEquals("q_1", detail.getModules().getFirst().getQuestions().getFirst().getQuestionKey());
        assertTrue(detail.getFiles().isEmpty());
        var denied = assertThrows(ServiceException.class, () -> downloads.requireAccessibleVersion(4L, 2));
        assertEquals(GsReportAccess.NOT_FOUND, denied.getMessage());
        verifyNoInteractions(files, fileVersions);
    }

    @Test
    void staffCanStillReadPublishedFileAndCurrentVersion() {
        when(access.scope()).thenReturn(new GsReportAccess.Scope(null, true, true));
        var row = reports.tasks(new GsReportQueryBo(), new PageQuery(10, 1)).getRows().getFirst();
        assertEquals(1, row.getPublishedFileCount());
        assertEquals("门店报告.pdf", reports.detail(1L, null).getFiles().getFirst().getFileName());
        assertEquals(2, downloads.requireAccessibleVersion(4L, null).getVersionNo());
    }
}
