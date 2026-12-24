package org.dromara.gs;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.GsAnswerSubmission;
import org.dromara.gs.answer.domain.bo.GsAnswerItemBo;
import org.dromara.gs.answer.domain.bo.GsAnswerSaveBo;
import org.dromara.gs.answer.mapper.GsAnswerItemMapper;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.answer.mapper.GsAnswerSubmissionMapper;
import org.dromara.gs.answer.service.GsAnswerSubmissions;
import org.dromara.gs.answer.service.GsAppAnswerService;
import org.dromara.gs.answer.service.GsAppTaskAccess;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.service.GsAttachmentService;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.questionnaire.engine.VisitorRenderFilter;
import org.dromara.gs.review.ai.GsAiDispatchService;
import org.dromara.gs.review.domain.bo.GsReturnBo;
import org.dromara.gs.review.service.GsReviewData;
import org.dromara.gs.review.service.GsReviewReturns;
import org.dromara.gs.review.service.GsReviewService;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.charset.StandardCharsets;
import java.sql.Statement;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 专用库临时表验证。使用真实答卷、附件、提交 Mapper，模拟身份、任务流转和外部服务。 */
@Tag("dev")
@EnabledIfEnvironmentVariable(named = "GS_PROGRESS_TEST_URL", matches = "jdbc:postgresql://[^/]+/mystery_it\\?.*")
class AnswerProgressDatabaseTest {
    private static final String FORM = """
        [{"type":"gsModule","field":"m_entry","title":"到店","children":[
          {"type":"radio","field":"q_3","title":"是否有接待","options":[{"label":"是","value":"yes"},{"label":"否","value":"no"}],
           "gs":{"kind":"single","required":true,"jumps":{"no":"q_8"}}},
          {"type":"input","field":"q_4","title":"接待用语","gs":{"kind":"text","required":true}},
          {"type":"gsAttachment","field":"q_5","title":"凭证","gs":{"kind":"image","required":true}},
          {"type":"input","field":"q_6","title":"备注","gs":{"kind":"text","required":false}},
          {"type":"input","field":"q_7","title":"内部","gs":{"kind":"text","hiddenFromVisitor":true}},
          {"type":"input","field":"q_8","title":"离店时间","gs":{"kind":"text","required":true}}
        ]}]
        """;

    @Test
    void submitAndCorrectBothDirections() throws Exception {
        var source = new DriverManagerDataSource(System.getenv("GS_PROGRESS_TEST_URL"),
            System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        var config = new MybatisConfiguration(new Environment("progress", new JdbcTransactionFactory(), source));
        config.setMapUnderscoreToCamelCase(true);
        config.addMapper(GsAnswerSheetMapper.class);
        config.addMapper(GsAnswerItemMapper.class);
        config.addMapper(GsAnswerSubmissionMapper.class);
        config.addMapper(GsAttachmentMapper.class);
        try (var session = new MybatisSqlSessionFactoryBuilder().build(config).openSession(false);
             var sql = session.getConnection().createStatement()) {
            try {
                assertEquals("mystery_it", session.getConnection().getCatalog());
                sql.execute("SET LOCAL search_path = pg_temp");
                for (String table : List.of("gs_answer_sheet", "gs_answer_item", "gs_attachment", "gs_answer_submission")) {
                    sql.execute("CREATE TEMP TABLE " + table + " (LIKE public." + table + " INCLUDING ALL) ON COMMIT DROP");
                }
                try (var columns = sql.executeQuery("SELECT * FROM pg_temp.gs_answer_sheet LIMIT 0")) {
                    var fields = columns.getMetaData();
                    boolean migrated = false;
                    for (int i = 1; i <= fields.getColumnCount(); i++) {
                        migrated |= "pending_questions".equals(fields.getColumnName(i));
                    }
                    if (!migrated) {
                        try (var in = getClass().getResourceAsStream("/db/migration/V20261224.0201__gs_answer_progress.sql")) {
                            assertNotNull(in);
                            sql.execute(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                        }
                    }
                }
                runFlow(session, sql);
            } finally {
                session.rollback(true);
            }
        }
    }

    private void runFlow(SqlSession session, Statement sql) throws Exception {
        var sheets = session.getMapper(GsAnswerSheetMapper.class);
        var items = session.getMapper(GsAnswerItemMapper.class);
        var files = session.getMapper(GsAttachmentMapper.class);
        var history = session.getMapper(GsAnswerSubmissionMapper.class);
        sql.execute("INSERT INTO gs_answer_sheet(sheet_id,task_id,visitor_id,version_id) VALUES (1,2,3,4)");
        var task = new GsTask();
        task.setTaskId(2L);
        task.setVisitorId(3L);
        task.setVersionId(4L);
        task.setRoundId(5L);
        task.setTenantId("000000");
        task.setStatus("doing");
        var access = mock(GsAppTaskAccess.class);
        var raw = QuestionnaireJson.read(FORM);
        var render = VisitorRenderFilter.filter(raw);
        var full = QuestionnaireSchemaParser.parse(raw);
        when(access.visibleSchema(4L)).thenReturn(new GsAppTaskAccess.Visible(4L, render,
            QuestionnaireSchemaParser.parse(render), full));
        when(access.requireOwnedTask(2L)).thenReturn(task);
        when(access.findSheet(2L, 3L)).thenAnswer(i -> sheets.selectById(1L));
        when(access.ensureSheet(any())).thenAnswer(i -> sheets.selectById(1L));
        when(access.read(eq(task), any())).thenAnswer(i -> i.<Supplier<?>>getArgument(1).get());
        when(access.write(eq(2L), any())).thenAnswer(i -> i.<Function<GsAppTaskAccess.Locked, ?>>getArgument(1)
            .apply(new GsAppTaskAccess.Locked(task, 3L)));
        var transition = mock(GsTaskTransitionService.class);
        var audit = mock(GsAuditLogService.class);
        var snapshots = new GsAnswerSubmissions(history);
        var service = new GsAppAnswerService(null, mock(GsRoundMapper.class), null, sheets, items, files,
            new GsAttachmentService(files, access, null, snapshots), access, transition, audit,
            mock(GsAiDispatchService.class), snapshots);
        var data = mock(GsReviewData.class);
        when(data.lockTask(2L)).thenReturn(task);
        when(data.sheetOf(task)).thenAnswer(i -> sheets.selectById(1L));
        when(data.itemsBySheet(List.of(1L))).thenAnswer(i -> Map.of(1L, items.selectList(null)));
        when(data.version(4L)).thenReturn(new GsReviewData.VersionInfo(4L, full, "pass_rate"));
        var review = new GsReviewService(data, null, null, mock(GsVisitorMapper.class), items, sheets,
            files, null, null, transition, audit, mock(GsNotifyService.class), null, null, null, mock(GsReviewReturns.class));

        assertEquals("q_3", current(service));
        assertThrows(ServiceException.class, () -> service.advance(2L, 4L, "q_3"));
        assertThrows(ServiceException.class, () -> service.submit(2L, 4L));
        save(service, "q_8", "提前写入", false);
        save(service, "q_3", "yes", true);
        assertEquals("q_3", current(service));
        save(service, "q_3", "no", true);
        service.advance(2L, 4L, "q_3");
        assertEquals("q_8", current(service));
        assertTrue(service.sheet(2L).getAnswers().isEmpty());
        assertThrows(ServiceException.class, () -> service.advance(2L, 4L, "q_3"));
        save(service, "q_3", "yes", false);
        save(service, "q_8", "17:30", true);
        service.advance(2L, 4L, "q_8");
        assertTrue(service.questionnaire(2L).isFinished());
        assertEquals(1, service.submit(2L, 4L).getSubmitCount());
        verify(transition).advance(task, "scoring", "submit");
        verify(audit, never()).lastVisitorReturnStatus(anyLong());

        when(audit.lastVisitorReturnStatus(2L)).thenReturn("scoring", "rescoring");
        correct(task, review);
        save(service, "q_3", "yes", true);
        service.advance(2L, 4L, "q_3");
        assertEquals("q_4", current(service));
        save(service, "q_4", "欢迎光临", true);
        service.advance(2L, 4L, "q_4");
        assertEquals("q_5", current(service));
        assertThrows(ServiceException.class, () -> service.advance(2L, 4L, "q_5"));
        sql.execute("INSERT INTO gs_attachment(attachment_id,sheet_id,task_id,visitor_id,question_key,file_name,"
            + "content_type,file_size,part_size,part_count,object_key,store,status) VALUES "
            + "(6,1,2,3,'q_5','front.png','image/png',12,12,1,'test','local','uploading')");
        session.clearCache();
        assertThrows(ServiceException.class, () -> service.advance(2L, 4L, "q_5"));
        sql.execute("UPDATE gs_attachment SET status='saved' WHERE attachment_id=6");
        session.clearCache();
        service.advance(2L, 4L, "q_5");
        assertEquals("q_6", current(service));
        service.advance(2L, 4L, "q_6");
        assertTrue(service.questionnaire(2L).isFinished());
        save(service, "q_8", "覆盖未退回题", false);
        assertEquals(2, service.submit(2L, 4L).getSubmitCount());
        verify(transition).advance(task, "rescoring", "submit");
        verify(transition).moveReview(task, "rescoring", "ck", false, null, "enter_review", null);

        correct(task, review);
        save(service, "q_3", "no", true);
        service.advance(2L, 4L, "q_3");
        assertTrue(service.questionnaire(2L).isFinished());
        assertEquals(3, service.submit(2L, 4L).getSubmitCount());
        verify(transition, times(2)).advance(task, "rescoring", "submit");
        verify(transition, times(2)).moveReview(task, "rescoring", "ck", false, null, "enter_review", null);
        var rows = history.selectList(null).stream().sorted(Comparator.comparing(GsAnswerSubmission::getSubmitNo)).toList();
        assertEquals(3, rows.size());
        assertEquals("archived", files.selectById(6L).getStatus());
        assertEquals(6L, GsAnswerSubmissions.attachmentRefs(rows.get(1)).getFirst().attachmentId());
        assertTrue(GsAnswerSubmissions.attachmentRefs(rows.get(2)).isEmpty());
        for (var row : rows) {
            var saved = QuestionnaireJson.read(row.getAnswers());
            assertEquals("17:30", saved.get("q_8").asString());
            assertEquals(row.getSubmitNo() == 2, saved.has("q_4"));
            assertEquals(row.getSubmitNo() == 2 ? "yes" : "no", saved.get("q_3").asString());
        }
    }

    private static void correct(GsTask task, GsReviewService review) {
        task.setStatus("scoring");
        task.setCurrentStep("ck");
        var request = new GsReturnBo();
        request.setStep("ck");
        request.setTarget("visitor");
        request.setQuestionKeys(List.of("q_3"));
        request.setReason("请核实接待情况");
        try (var guard = mockStatic(GsTenantGuard.class); var staff = mockStatic(GsStaffGuard.class);
             var permissions = mockStatic(StpUtil.class)) {
            permissions.when(() -> StpUtil.hasPermission("gs:review:judge")).thenReturn(true);
            review.returnTask(2L, request);
        }
        task.setStatus("returned");
    }

    private static String current(GsAppAnswerService service) {
        var form = service.questionnaire(2L);
        assertEquals(1, form.getQuestions().size());
        return form.getQuestions().getFirst().getQuestionKey();
    }

    private static void save(GsAppAnswerService service, String key, String value, boolean allowed) {
        var item = new GsAnswerItemBo();
        item.setQuestionKey(key);
        item.setValue(value);
        var bo = new GsAnswerSaveBo();
        bo.setVersionId(4L);
        bo.setItems(List.of(item));
        var result = service.saveAnswers(2L, bo);
        assertEquals(allowed ? List.of(key) : List.of(), result.getSaved());
        assertEquals(allowed ? 0 : 1, result.getRejected().size());
    }
}
