package org.dromara.gs.exam.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.attachment.store.GsObjectStore.StoredPart;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.exam.GsExamMaterialRules;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.GsExamMaterial;
import org.dromara.gs.exam.domain.GsExamPaper;
import org.dromara.gs.exam.domain.GsExamPaperVersion;
import org.dromara.gs.exam.domain.bo.GsExamDraftBo;
import org.dromara.gs.exam.domain.bo.GsExamMaterialInitBo;
import org.dromara.gs.exam.mapper.GsExamMaterialMapper;
import org.dromara.gs.exam.mapper.GsExamPaperMapper;
import org.dromara.gs.exam.mapper.GsExamPaperVersionMapper;
import org.dromara.gs.questionnaire.domain.GsProject;
import org.dromara.gs.questionnaire.mapper.GsProjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 试卷发布的检查与并发，以及材料分片与格式规则
 */
@Tag("dev")
@Tag("prod")
class GsExamPaperServiceTest {

    private static final String QUESTIONS = """
        [{"key":"q1","kind":"single","title":"题","options":[{"value":"a","label":"甲"},{"value":"b","label":"乙"}],
          "answer":["a"],"score":1,"analysis":""}]""";

    private final GsExamPaperMapper papers = mock(GsExamPaperMapper.class);
    private final GsExamPaperVersionMapper versions = mock(GsExamPaperVersionMapper.class);
    private final GsProjectMapper projects = mock(GsProjectMapper.class);
    private final GsExamPaperService service = new GsExamPaperService(papers, versions, projects,
        mock(GsExamMaterialService.class), mock(GsAuditLogService.class));
    private MockedStatic<StpUtil> stp;
    private MockedStatic<TenantHelper> tenant;
    private MockedStatic<LoginHelper> login;

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> c : List.of(GsExamPaper.class, GsExamPaperVersion.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), c);
        }
    }

    @BeforeEach
    void open() {
        stp = mockStatic(StpUtil.class);
        tenant = mockStatic(TenantHelper.class);
        login = mockStatic(LoginHelper.class);
        tenant.when(TenantHelper::getTenantId).thenReturn("123456");
        GsProject project = new GsProject();
        project.setStatus("0");
        when(projects.selectById(20L)).thenReturn(project);
    }

    @AfterEach
    void close() {
        stp.close();
        tenant.close();
        login.close();
    }

    private GsExamPaper paper(String scope) {
        GsExamPaper p = new GsExamPaper();
        p.setPaperId(7L);
        p.setScope(scope);
        p.setProjectId(20L);
        p.setDraftQuestions(QUESTIONS);
        p.setDraftMaterials("[]");
        p.setDraftHash("new");
        p.setPassRate(100);
        p.setMaxAttempts(0);
        p.setLatestVersionNo(1);
        p.setStatus("0");
        when(papers.selectById(7L)).thenReturn(p);
        GsExamPaperVersion v = new GsExamPaperVersion();
        v.setContentHash("old");
        when(versions.selectOne(any(), org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(v);
        return p;
    }

    @Test
    void publishSnapshotsDraftAsNextVersion() {
        paper("project");
        when(papers.update(any(), any())).thenReturn(1);
        assertEquals(2, service.publish(GsExamSpace.PROJECT, 7L));
        ArgumentCaptor<GsExamPaperVersion> saved = ArgumentCaptor.forClass(GsExamPaperVersion.class);
        verify(versions).insert(saved.capture());
        assertEquals(QUESTIONS, saved.getValue().getQuestions());
        assertEquals("new", saved.getValue().getContentHash());
    }

    @Test
    void publishStopsWhenDraftChangedConcurrently() {
        paper("project");
        when(papers.update(any(), any())).thenReturn(0);
        assertThrows(ServiceException.class, () -> service.publish(GsExamSpace.PROJECT, 7L));
        verify(versions, never()).insert(any(GsExamPaperVersion.class));
    }

    @Test
    void publishRejectsUnchangedOrDisabledPaper() {
        paper("project").setDraftHash("old");
        assertTrue(assertThrows(ServiceException.class, () -> service.publish(GsExamSpace.PROJECT, 7L)).getMessage().contains("相同"));
        paper("project").setStatus("1");
        assertTrue(assertThrows(ServiceException.class, () -> service.publish(GsExamSpace.PROJECT, 7L)).getMessage().contains("停用"));
    }

    @Test
    void projectEndpointCannotTouchGlobalPaper() {
        paper("global");
        assertEquals("试卷不存在", assertThrows(ServiceException.class, () -> service.publish(GsExamSpace.PROJECT, 7L)).getMessage());
    }

    @Test
    void archivedProjectAllowsReadingButRejectsPaperWrites() {
        paper("project");
        GsProject archived = new GsProject();
        archived.setStatus("1");
        when(projects.selectById(20L)).thenReturn(archived);

        assertDoesNotThrow(() -> service.require(GsExamSpace.PROJECT, 7L));
        assertThrows(ServiceException.class, () -> service.saveDraft(GsExamSpace.PROJECT, 7L, new GsExamDraftBo()));
        assertThrows(ServiceException.class, () -> service.publish(GsExamSpace.PROJECT, 7L));
        assertThrows(ServiceException.class, () -> service.updateStatus(GsExamSpace.PROJECT, 7L, "1"));
        assertThrows(ServiceException.class, () -> service.remove(GsExamSpace.PROJECT, 7L));
        verify(papers, never()).update(any(), any());
        verify(papers, never()).delete(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void uploadThatStartedBeforeArchivingCannotBeContinuedOrCompleted() {
        paper("project");
        GsProject archived = new GsProject();
        archived.setStatus("1");
        when(projects.selectById(20L)).thenReturn(archived);
        GsExamMaterialMapper materials = mock(GsExamMaterialMapper.class);
        GsObjectStore store = mock(GsObjectStore.class);
        GsExamMaterialService service = new GsExamMaterialService(materials, papers, projects, store);
        GsExamMaterial m = new GsExamMaterial();
        m.setPaperId(7L);
        m.setMaterialId(8L);
        m.setStore("local");
        m.setStatus(GsExamMaterialRules.UPLOADING);
        when(store.mode()).thenReturn("local");
        when(materials.selectById(8L)).thenReturn(m);

        assertThrows(ServiceException.class, () -> service.init(GsExamSpace.PROJECT, 7L, new GsExamMaterialInitBo()));
        assertThrows(ServiceException.class, () -> service.partUrls(GsExamSpace.PROJECT, 8L, List.of(1)));
        assertThrows(ServiceException.class, () -> service.requireWritablePart(GsExamSpace.PROJECT, 8L, 1));
        assertThrows(ServiceException.class, () -> service.complete(GsExamSpace.PROJECT, 8L));
        verify(materials, never()).insert(any(GsExamMaterial.class));
        verify(materials, never()).update(any(), any());
        m.setStatus(GsExamMaterialRules.SAVED);
        assertEquals(m, service.requireViewable(GsExamSpace.PROJECT, 8L));
    }

    @Test
    void materialPartsMustBeCompleteAndSized() {
        GsExamMaterial m = new GsExamMaterial();
        m.setPartSize(8);
        m.setPartCount(2);
        m.setFileSize(11L);
        assertDoesNotThrow(() -> GsExamMaterialService.requireAllParts(m, List.of(new StoredPart(1, "x", 8), new StoredPart(2, "y", 3))));
        assertThrows(ServiceException.class, () -> GsExamMaterialService.requireAllParts(m, List.of(new StoredPart(1, "x", 8))));
        assertThrows(ServiceException.class,
            () -> GsExamMaterialService.requireAllParts(m, List.of(new StoredPart(1, "x", 8), new StoredPart(2, "y", 4))));
    }

    @Test
    void materialAcceptsOnlyPdfAndMp4WithinLimits() {
        assertEquals("pdf", GsExamMaterialRules.validate("培训.PDF", "application/pdf", 10L));
        assertEquals("mp4", GsExamMaterialRules.validate("a.mp4", "video/mp4", 200L * 1024 * 1024));
        assertThrows(ServiceException.class, () -> GsExamMaterialRules.validate("a.pptx", "application/pdf", 10L));
        assertThrows(ServiceException.class, () -> GsExamMaterialRules.validate("a.pdf", "application/pdf", 101L * 1024 * 1024));
        assertThrows(ServiceException.class, () -> GsExamMaterialRules.validate("a.mp4", "video/mp4", 1025L * 1024 * 1024));
    }
}
