package org.dromara.gs.attachment;

/**
 * 附件状态与存储类型
 *
 * @author jin
 */
public interface GsAttachmentStatus {
    /** 上传中 */
    String UPLOADING = "uploading";
    /** 合并中（锁内确认分片齐全后置为此状态，存储端合并与读文件头在事务外完成，可重试恢复） */
    String MERGING = "merging";
    /** 已保存 */
    String SAVED = "saved";
    /** 已清除 */
    String CLEARED = "cleared";
    /** 已退出当前答卷，原件仍由历史快照引用 */
    String ARCHIVED = "archived";
    /** 仅历史快照引用，原件已按保存期限清除 */
    String ARCHIVED_CLEARED = "archived_cleared";
    /** 存储：对象存储 */
    String STORE_S3 = "s3";
    /** 存储：本地磁盘（仅开发测试） */
    String STORE_LOCAL = "local";
}
