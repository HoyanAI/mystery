package org.dromara.system.controller.system;

import org.dromara.common.core.domain.R;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("dev")
@Tag("prod")
class SimpleOssControllerTest {

    @Test
    void localUploadCreatesDateDirectoriesAndPreservesBytes() throws Exception {
        byte[] content = "QA local upload".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        R<Map<String, Object>> result = new SimpleOssController().localUpload(
            new MockMultipartFile("file", "qa.txt", "text/plain", content) {
                private boolean transferred;

                @Override
                public long getSize() {
                    if (transferred) {
                        throw new IllegalStateException("Multipart temporary file was moved");
                    }
                    return super.getSize();
                }

                @Override
                public void transferTo(java.io.File destination) throws java.io.IOException {
                    super.transferTo(destination);
                    transferred = true;
                }
            });
        assertEquals(R.SUCCESS, result.getCode(), result.getMsg());
        assertEquals((long) content.length, result.getData().get("size"));
        Path saved = Path.of((String) result.getData().get("localPath"));
        try {
            org.junit.jupiter.api.Assertions.assertArrayEquals(content, Files.readAllBytes(saved));
        } finally {
            Files.deleteIfExists(saved);
        }
    }

    @Test
    @DisplayName("对象存储密钥未配置时，上传返回明确的失败提示")
    void uploadFailsClearlyWhenCredentialsMissing() {
        SimpleOssController controller = new SimpleOssController();
        ReflectionTestUtils.setField(controller, "accessKey", "");
        ReflectionTestUtils.setField(controller, "secretKey", "");

        R<Map<String, Object>> result = controller.simpleUpload(
            new MockMultipartFile("file", "a.txt", "text/plain", new byte[]{1}));

        assertEquals(R.FAIL, result.getCode());
        assertTrue(result.getMsg().contains("对象存储未配置"), result.getMsg());
    }
}
