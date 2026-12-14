package org.dromara.gs.attachment.store;

import java.io.InputStream;
import java.time.Duration;
import java.util.List;

/**
 * 附件对象存储。按分片上传：初始化、取各分片的上传地址、列出已传分片、合并、放弃；
 * 另提供读文件头（校验真实类型）、预签名下载与删除。
 * <p>
 * 实现按 {@code gs.storage.mode} 二选一：{@code s3}（公共对象存储模块，生产）、{@code local}（本地磁盘，仅开发测试）。
 * 对象键由调用方生成（只含编号和固定文件名），实现不接触用户给的文件名。
 *
 * @author jin
 */
public interface GsObjectStore {

    /** 已存在的分片 */
    record StoredPart(int partNumber, String etag, long size) {
    }

    /** 存储类型，写入 gs_attachment.store：{@code s3} 或 {@code local} */
    String mode();

    /**
     * 初始化分片上传
     *
     * @return 分片上传编号
     */
    String initiate(String key, String contentType);

    /**
     * 某个分片的预签名上传地址（客户端 PUT 原始字节）。返回 null 表示该存储没有直传地址，
     * 由服务自己的分片接口 {@code PUT /gs/m/attachments/{id}/parts/{n}} 承接
     */
    String presignPart(String key, String uploadId, int partNumber, Duration ttl);

    /**
     * 列出已上传的分片，按分片号升序
     */
    List<StoredPart> listParts(String key, String uploadId);

    /**
     * 合并全部分片为对象
     */
    void complete(String key, String uploadId, List<StoredPart> parts);

    /**
     * 放弃分片上传并释放已传分片
     */
    void abort(String key, String uploadId);

    /**
     * 读对象开头的若干字节（不足时返回实际长度）
     */
    byte[] readHead(String key, int length);

    /**
     * 预签名下载（预览）地址。返回 null 表示该存储没有直连地址，由服务自己的内容接口承接
     */
    String presignDownload(String key, Duration ttl);

    /**
     * 合并后的对象是否已存在（S3 用 HEAD，本地看合并文件）。对象键只对应一个附件，存在即说明已合并
     */
    boolean exists(String key);

    /**
     * 异常是否表示“分片上传不存在”（已合并或已放弃）。本地存储没有这类异常，恒为 false
     */
    boolean isUploadGone(RuntimeException e);

    /**
     * 单次上传整个对象（小文件，如口述录音）。调用方保证 size 与流长度一致且已做过大小校验；
     * 对象已存在时覆盖
     */
    void put(String key, InputStream in, long size, String contentType);

    /**
     * 删除对象（不存在时不报错）
     */
    void delete(String key);
}
