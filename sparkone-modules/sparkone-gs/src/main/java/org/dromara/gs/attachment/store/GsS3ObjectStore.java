package org.dromara.gs.attachment.store;

import org.dromara.common.oss.core.OssClient;
import org.dromara.common.oss.factory.OssFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.List;

/**
 * 对象存储实现：用默认对象存储配置（{@link OssFactory#instance()}）做分片上传。访问员的附件预览经应用鉴权。
 * 部署时存储桶需允许跨域 PUT，并暴露 ETag 响应头。
 *
 * @author jin
 */
@Component
@ConditionalOnProperty(name = "gs.storage.mode", havingValue = "s3", matchIfMissing = true)
public class GsS3ObjectStore implements GsObjectStore {

    @Override
    public String mode() {
        return "s3";
    }

    @Override
    public String initiate(String key, String contentType) {
        return client().createMultipartUpload(key, contentType);
    }

    @Override
    public String presignPart(String key, String uploadId, int partNumber, Duration ttl) {
        return client().presignUploadPart(key, uploadId, partNumber, ttl);
    }

    @Override
    public List<StoredPart> listParts(String key, String uploadId) {
        return client().listParts(key, uploadId).stream()
            .map(p -> new StoredPart(p.partNumber(), p.eTag(), p.size())).toList();
    }

    @Override
    public void complete(String key, String uploadId, List<StoredPart> parts) {
        client().completeMultipartUpload(key, uploadId, parts.stream()
            .map(p -> new OssClient.PartInfo(p.partNumber(), p.etag(), p.size())).toList());
    }

    @Override
    public void abort(String key, String uploadId) {
        client().abortMultipartUpload(key, uploadId);
    }

    @Override
    public byte[] readHead(String key, int length) {
        return client().getObjectRange(key, 0, Math.max(0, length - 1));
    }

    @Override
    public String presignDownload(String key, Duration ttl) {
        return client().getPrivateUrl(key, ttl);
    }

    /** 鉴权后的访问员预览，直接写入响应流。 */
    public void download(String key, OutputStream out) {
        client().download(key, out, null);
    }

    @Override
    public boolean exists(String key) {
        return client().objectExists(key);
    }

    @Override
    public boolean isUploadGone(RuntimeException e) {
        return OssClient.isNoSuchUpload(e);
    }

    @Override
    public void put(String key, InputStream in, long size, String contentType) {
        client().upload(in, key, size, contentType);
    }

    @Override
    public void delete(String key) {
        client().delete(key);
    }

    private static OssClient client() {
        return OssFactory.instance();
    }
}
