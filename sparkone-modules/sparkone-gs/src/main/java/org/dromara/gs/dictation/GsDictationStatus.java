package org.dromara.gs.dictation;

/**
 * 口述记录状态
 *
 * @author jin
 */
public interface GsDictationStatus {
    /** 转写中 */
    String TRANSCRIBING = "transcribing";
    /** 完成 */
    String DONE = "done";
    /** 失败 */
    String FAILED = "failed";
    /** 已清理（超过保存期限，录音已删除） */
    String CLEARED = "cleared";
}
