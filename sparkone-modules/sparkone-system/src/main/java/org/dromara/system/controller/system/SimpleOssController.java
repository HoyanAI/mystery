package org.dromara.system.controller.system;

import cn.hutool.core.util.IdUtil;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.utils.DateUtils;
import org.dromara.common.core.utils.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * 简单OSS上传控制器
 * 专门用于大文件上传，避免框架复杂处理
 *
 * @author AI Assistant
 */
@Slf4j
@RestController
@RequestMapping("/simple-oss")
public class SimpleOssController {

    // OSS配置 - 可以通过配置文件注入
    @Value("${simple-oss.endpoint:127.0.0.1:9000}")
    private String endpoint;

    @Value("${simple-oss.access-key:}")
    private String accessKey;

    @Value("${simple-oss.secret-key:}")
    private String secretKey;

    @Value("${simple-oss.bucket-name:ruoyi}")
    private String bucketName;

    @Value("${simple-oss.use-https:false}")
    private boolean useHttps;

    /**
     * 简单直接的文件上传 - 使用HTTP直接上传到MinIO
     *
     * @param file 上传的文件
     * @return 上传结果
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<Map<String, Object>> simpleUpload(@RequestPart("file") MultipartFile file) {
        try {
            // 验证文件
            if (file == null || file.isEmpty()) {
                return R.fail("文件不能为空");
            }

            // 文件大小检查
            long maxSize = 500 * 1024 * 1024L; // 500MB
            if (file.getSize() > maxSize) {
                return R.fail("文件大小不能超过500MB");
            }

            // 文件名安全检查
            String originalFilename = file.getOriginalFilename();
            if (originalFilename == null || originalFilename.trim().isEmpty()) {
                return R.fail("文件名不能为空");
            }

            // 生成文件名 - 获取文件扩展名
            String extension = "";
            if (originalFilename.contains(".")) {
                extension = originalFilename.substring(originalFilename.lastIndexOf("."));
            }
            String fileName = generateFileName(extension);

            // 使用流式上传
            String fileUrl = streamUploadToMinIO(file, fileName);

            // 构建返回结果
            Map<String, Object> resultMap = new HashMap<>();
            resultMap.put("fileName", originalFilename);
            resultMap.put("url", fileUrl);
            resultMap.put("size", file.getSize());
            resultMap.put("eTag", "stream-upload");

            return R.ok("文件上传成功", resultMap);

        } catch (Exception e) {
            return R.fail("文件上传失败: " + e.getMessage());
        }
    }

    /**
     * 生成文件名
     */
    private String generateFileName(String extension) {
        String uuid = IdUtil.fastSimpleUUID();
        String datePath = DateUtils.datePath();
        return datePath + "/" + uuid + (StringUtils.isNotEmpty(extension) ? extension : "");
    }

    /**
     * 计算AWS S3签名
     */
    private String calculateSignature(String stringToSign, String secretKey) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA1");
        SecretKeySpec signingKey = new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA1");
        mac.init(signingKey);
        byte[] rawHmac = mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(rawHmac);
    }

    /**
     * 流式上传到MinIO - 使用原生HttpURLConnection支持真正的流式传输
     */
    private String streamUploadToMinIO(MultipartFile file, String fileName) throws Exception {
        if (accessKey.isBlank() || secretKey.isBlank()) {
            throw new IllegalStateException("对象存储未配置，请设置 OSS_ACCESS_KEY 和 OSS_SECRET_KEY");
        }
        log.info("=== 开始流式上传到MinIO ===");
        log.info("配置信息 - endpoint: {}, bucket: {}, useHttps: {}", endpoint, bucketName, useHttps);
        log.info("文件信息 - 文件名: {}, 大小: {} bytes, Content-Type: {}", fileName, file.getSize(), file.getContentType());

        // 构建上传URL
        String uploadUrl = String.format("%s://%s/%s/%s",
            useHttps ? "https" : "http",
            endpoint,
            bucketName,
            fileName);
        log.info("上传URL: {}", uploadUrl);

        // 构建要签名的字符串 - 简化版本，不包含Date
        String stringToSign = "PUT\n" +
            "\n" +
            (file.getContentType() != null ? file.getContentType() : "application/octet-stream") + "\n" +
            "\n" +  // 空的Date字段
            "/" + bucketName + "/" + fileName;
        log.info("签名字符串:\n{}", stringToSign);

        // 计算签名
        String signature = calculateSignature(stringToSign, secretKey);
        String authorization = "AWS " + accessKey + ":" + signature;
        log.info("Authorization: {}", authorization);

        // 使用HttpURLConnection进行流式上传
        java.net.URL url = new java.net.URL(uploadUrl);
        java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection();
        log.info("创建连接成功");

        try {
            connection.setRequestMethod("PUT");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(file.getSize());
            connection.setConnectTimeout(120000); // 2分钟连接超时
            connection.setReadTimeout(1800000);   // 30分钟读取超时
            log.info("设置连接参数完成 - 连接超时: 120s, 读取超时: 1800s");

            // 设置请求头
            connection.setRequestProperty("Host", endpoint);
            connection.setRequestProperty("Content-Type", file.getContentType() != null ? file.getContentType() : "application/octet-stream");
            connection.setRequestProperty("Content-Length", String.valueOf(file.getSize()));
            connection.setRequestProperty("Authorization", authorization);
            log.info("设置请求头完成 - Host: {}, Content-Type: {}, Authorization: {}",
                endpoint, file.getContentType(), authorization);

            // 流式写入文件数据
            log.info("开始写入文件数据...");
            long bytesWritten = 0;
            try (java.io.OutputStream outputStream = connection.getOutputStream();
                 java.io.InputStream inputStream = file.getInputStream()) {

                byte[] buffer = new byte[8192]; // 8KB缓冲区
                int bytesRead;
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                    bytesWritten += bytesRead;
                    if (bytesWritten % (1024 * 1024) == 0) { // 每1MB输出一次进度
                        log.info("已写入: {} MB", bytesWritten / (1024 * 1024));
                    }
                }
                outputStream.flush();
                log.info("文件数据写入完成，总计: {} bytes", bytesWritten);
            }

            // 检查响应
            log.info("开始获取响应...");
            int responseCode = connection.getResponseCode();
            String responseMessage = connection.getResponseMessage();
            log.info("响应状态码: {}, 响应消息: {}", responseCode, responseMessage);

            if (responseCode != 200 && responseCode != 201) {
                // 读取错误响应
                String errorResponse = "";
                try (java.io.InputStream errorStream = connection.getErrorStream()) {
                    if (errorStream != null) {
                        errorResponse = new String(errorStream.readAllBytes(), StandardCharsets.UTF_8);
                        log.error("错误响应内容: {}", errorResponse);
                    }
                }

                // 读取响应头信息
                log.error("响应头信息:");
                connection.getHeaderFields().forEach((key, values) ->
                    log.error("  {}: {}", key, values));

                throw new RuntimeException("上传失败，状态码: " + responseCode + ", 响应: " + errorResponse);
            }

            log.info("=== 上传成功完成 ===");
            return uploadUrl;

        } finally {
            connection.disconnect();
            log.info("连接已关闭");
        }
    }

    /**
     * 本地文件上传测试 - 保存到本地文件系统
     */
    @PostMapping(value = "/local-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<Map<String, Object>> localUpload(@RequestPart("file") MultipartFile file) {
        log.info("收到本地上传请求");
        try {
            // 验证文件
            if (file == null || file.isEmpty()) {
                return R.fail("文件不能为空");
            }

            // 文件大小检查
            long maxSize = 500 * 1024 * 1024L; // 500MB
            long fileSize = file.getSize();
            if (fileSize > maxSize) {
                return R.fail("文件大小不能超过500MB");
            }

            // 生成文件名
            String originalFilename = file.getOriginalFilename();
            String extension = "";
            if (originalFilename != null && originalFilename.contains(".")) {
                extension = originalFilename.substring(originalFilename.lastIndexOf("."));
            }
            String fileName = generateFileName(extension);

            // 创建本地存储目录
            String uploadDir = System.getProperty("java.io.tmpdir") + "/simple-upload/";
            java.io.File dir = new java.io.File(uploadDir);
            if (!dir.exists()) {
                dir.mkdirs();
            }

            // 保存文件到本地
            String filePath = uploadDir + fileName;
            java.io.File localFile = new java.io.File(filePath);
            java.nio.file.Files.createDirectories(localFile.toPath().getParent());
            log.info("开始保存文件到本地: {}", filePath);
            file.transferTo(localFile);
            log.info("本地文件保存成功，大小: {} bytes", localFile.length());

            // 构建返回结果
            Map<String, Object> resultMap = new HashMap<>();
            resultMap.put("fileName", originalFilename);
            resultMap.put("localPath", filePath);
            resultMap.put("size", fileSize);
            resultMap.put("exists", localFile.exists());
            resultMap.put("actualSize", localFile.length());

            return R.ok("文件上传成功（本地存储）", resultMap);

        } catch (Exception e) {
            return R.fail("文件上传失败: " + e.getMessage());
        }
    }

    /**
     * 真正的流式上传 - 使用HttpURLConnection
     */
    @PostMapping(value = "/stream-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<Map<String, Object>> streamUpload(@RequestPart("file") MultipartFile file) {
        log.info("收到流式上传请求");
        try {
            // 验证文件
            if (file == null || file.isEmpty()) {
                return R.fail("文件不能为空");
            }

            // 文件大小检查
            long maxSize = 500 * 1024 * 1024L; // 500MB
            if (file.getSize() > maxSize) {
                return R.fail("文件大小不能超过500MB");
            }

            // 文件名安全检查
            String originalFilename = file.getOriginalFilename();
            if (originalFilename == null || originalFilename.trim().isEmpty()) {
                return R.fail("文件名不能为空");
            }

            // 生成文件名 - 获取文件扩展名
            String extension = "";
            if (originalFilename.contains(".")) {
                extension = originalFilename.substring(originalFilename.lastIndexOf("."));
            }
            String fileName = generateFileName(extension);

            // 使用流式上传
            String fileUrl = streamUploadToMinIO(file, fileName);

            // 构建返回结果
            Map<String, Object> resultMap = new HashMap<>();
            resultMap.put("fileName", originalFilename);
            resultMap.put("url", fileUrl);
            resultMap.put("size", file.getSize());
            resultMap.put("method", "stream-upload");

            return R.ok("文件上传成功（流式上传）", resultMap);

        } catch (Exception e) {
            log.error("流式上传失败", e);
            return R.fail("文件上传失败: " + e.getMessage());
        }
    }
}
