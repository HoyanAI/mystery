package org.dromara.gs.exam.controller;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.http.HttpServletResponse;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.exam.service.GsExamMaterialService;
import org.dromara.gs.exam.service.GsExamPaperService;
import org.dromara.gs.exam.service.GsExamRecordService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;

/** 导题和模板在读文件或写响应之前验证具体考试空间的权限。 */
@Tag("dev")
@Tag("prod")
class GsExamPaperControllerTest {

    private final GsExamPaperController controller = new GsExamPaperController(mock(GsExamPaperService.class),
        mock(GsExamMaterialService.class), mock(GsExamRecordService.class));

    @Test
    void projectPermissionCannotUseGlobalImportOrTemplate() {
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.checkPermission("gs:examGlobal:edit"))
                .thenThrow(new NotPermissionException("gs:examGlobal:edit"));
            assertPermissionDeniedBeforeIo("global");
        }
    }

    @Test
    void globalPermissionCannotUseProjectImportOrTemplate() {
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.checkPermission("gs:exam:edit"))
                .thenThrow(new NotPermissionException("gs:exam:edit"));
            assertPermissionDeniedBeforeIo("project");
        }
    }

    @Test
    void invalidScopeCannotImportOrDownloadTemplate() {
        MultipartFile file = mock(MultipartFile.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        assertThrows(ServiceException.class, () -> controller.importQuestions("unknown", file));
        assertThrows(ServiceException.class, () -> controller.importTemplate("unknown", response));
        verifyNoInteractions(file, response);
    }

    private void assertPermissionDeniedBeforeIo(String scope) {
        MultipartFile file = mock(MultipartFile.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        assertThrows(NotPermissionException.class, () -> controller.importQuestions(scope, file));
        assertThrows(NotPermissionException.class, () -> controller.importTemplate(scope, response));
        verifyNoInteractions(file, response);
    }
}
