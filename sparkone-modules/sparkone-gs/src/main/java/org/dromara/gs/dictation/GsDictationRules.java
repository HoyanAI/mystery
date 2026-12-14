package org.dromara.gs.dictation;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.attachment.GsAttachmentRules;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;

import java.util.Locale;
import java.util.Map;

/**
 * 口述规则（纯 Java）：题目资格、录音格式与文件头、大小与时长上限
 *
 * @author jin
 */
public final class GsDictationRules {

    /** 单个录音上限：20 MB */
    public static final long MAX_FILE_SIZE = 20L * 1024 * 1024;
    /** 时长范围（秒） */
    public static final int MIN_DURATION = 1;
    public static final int MAX_DURATION = 600;
    /** 同一题最多的口述记录数 */
    public static final int MAX_PER_QUESTION = 20;
    /** 访问员改写原文的字数上限 */
    public static final int MAX_TRANSCRIPT = 5000;
    /** 读文件头的字节数 */
    public static final int HEAD_LENGTH = 32;

    /** 规范扩展名 -> 内容类型（以扩展名为准，不信任客户端上报的类型） */
    private static final Map<String, String> CONTENT_TYPES = Map.of(
        "webm", "audio/webm",
        "ogg", "audio/ogg",
        "m4a", "audio/mp4",
        "mp4", "audio/mp4",
        "mp3", "audio/mpeg",
        "wav", "audio/wav");

    /** 客户端内容类型 -> 扩展名（文件名没有扩展名时兜底） */
    private static final Map<String, String> EXT_BY_TYPE = Map.of(
        "audio/webm", "webm",
        "video/webm", "webm",
        "audio/ogg", "ogg",
        "audio/mp4", "m4a",
        "audio/x-m4a", "m4a",
        "audio/mpeg", "mp3",
        "audio/mp3", "mp3",
        "audio/wav", "wav",
        "audio/x-wav", "wav");

    private GsDictationRules() {
    }

    /** 题目是否可以口述：开了转写，题型为文本或多行文本 */
    public static boolean eligible(QuestionnaireSchema.Question q) {
        return q != null && q.transcribe && ("text".equals(q.kind) || "textarea".equals(q.kind));
    }

    /** 校验题目可以口述，不可以时抛出带原因的错误 */
    public static void requireEligible(QuestionnaireSchema.Question q) {
        if (q == null) {
            throw new ServiceException("题目不存在或不可作答");
        }
        if (!"text".equals(q.kind) && !"textarea".equals(q.kind)) {
            throw new ServiceException("该题不是文本题，不能口述");
        }
        if (!q.transcribe) {
            throw new ServiceException("该题未开启口述转写");
        }
    }

    /** 时长必须在 1 到 600 秒 */
    public static void validateDuration(Integer durationSec) {
        if (durationSec == null || durationSec < MIN_DURATION || durationSec > MAX_DURATION) {
            throw new ServiceException("录音时长必须在 " + MIN_DURATION + " 到 " + MAX_DURATION + " 秒之间");
        }
    }

    /**
     * 校验文件名（扩展名）、大小与文件头，返回规范扩展名
     *
     * @param fileName    原始文件名，可空
     * @param contentType 客户端上报的内容类型，仅在文件名没有扩展名时兜底
     * @param size        文件大小（字节）
     * @param head        文件开头的字节
     */
    public static String validateFile(String fileName, String contentType, long size, byte[] head) {
        if (size <= 0) {
            throw new ServiceException("录音文件不能为空");
        }
        if (size > MAX_FILE_SIZE) {
            throw new ServiceException("录音文件不能超过 20 MB");
        }
        String ext = fileName == null ? null : GsAttachmentRules.extension(fileName);
        if (ext == null) {
            ext = EXT_BY_TYPE.get(baseType(contentType));
        }
        if (ext == null || !CONTENT_TYPES.containsKey(ext)) {
            throw new ServiceException("录音格式不支持，仅支持：webm、ogg、m4a、mp4、mp3、wav");
        }
        if (!matchesHeader(ext, head)) {
            throw new ServiceException("录音文件内容与格式不一致");
        }
        return ext;
    }

    /** 规范扩展名对应的内容类型 */
    public static String contentTypeOf(String ext) {
        return CONTENT_TYPES.get(ext);
    }

    /**
     * 文件头是否与扩展名一致。webm 为 1A45DFA3；ogg 为 OggS；m4a、mp4 第 5 到 8 字节为 ftyp；
     * mp3、wav 与附件规则一致（ID3 或帧同步；RIFF....WAVE）
     */
    public static boolean matchesHeader(String ext, byte[] h) {
        if (ext == null || h == null) {
            return false;
        }
        return switch (ext) {
            case "webm" -> h.length >= 4 && (h[0] & 0xFF) == 0x1A && (h[1] & 0xFF) == 0x45
                && (h[2] & 0xFF) == 0xDF && (h[3] & 0xFF) == 0xA3;
            case "ogg" -> h.length >= 4 && h[0] == 'O' && h[1] == 'g' && h[2] == 'g' && h[3] == 'S';
            case "m4a", "mp4" -> GsAttachmentRules.matchesHeader("mp4", h);
            case "mp3", "wav" -> GsAttachmentRules.matchesHeader(ext, h);
            default -> false;
        };
    }

    private static String baseType(String contentType) {
        if (contentType == null) {
            return "";
        }
        int semi = contentType.indexOf(';');
        return (semi < 0 ? contentType : contentType.substring(0, semi)).trim().toLowerCase(Locale.ROOT);
    }
}
