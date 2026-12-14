package org.dromara.gs.attachment;

import org.dromara.common.core.exception.ServiceException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 附件格式规则（纯 Java）：题型白名单、与题目设置求交集、扩展名与内容类型对应、文件头识别。
 * <p>
 * 白名单：image 为 jpg、jpeg、png；audio 为 mp3、wav、aac；video 为 mp4；document 为 pdf。
 * 题目设置（{@code gs.attachmentFormats}）为空取全部白名单；与白名单交集为空则不允许任何上传。
 * 校验分两步：初始化时看扩展名、内容类型、大小；合并后读文件头看真实类型，三者都要对上。
 *
 * @author jin
 */
public final class GsAttachmentRules {

    /** 单个附件上限：2 GB */
    public static final long MAX_FILE_SIZE = 2L * 1024 * 1024 * 1024;
    /** 分片大小：8 MB */
    public static final int PART_SIZE = 8 * 1024 * 1024;
    /** 题目没有设置数量上限时，每题最多的附件数 */
    public static final int DEFAULT_MAX_COUNT = 9;
    /** 读文件头的字节数 */
    public static final int HEAD_LENGTH = 32;

    /** 题型 -> 白名单（规范扩展名，jpeg 归为 jpg） */
    private static final Map<String, List<String>> WHITELIST = Map.of(
        "image", List.of("jpg", "png"),
        "audio", List.of("mp3", "wav", "aac"),
        "video", List.of("mp4"),
        "document", List.of("pdf"));

    /** 规范扩展名 -> 允许的内容类型 */
    private static final Map<String, Set<String>> CONTENT_TYPES = new LinkedHashMap<>();

    static {
        CONTENT_TYPES.put("jpg", Set.of("image/jpeg", "image/jpg", "image/pjpeg"));
        CONTENT_TYPES.put("png", Set.of("image/png"));
        CONTENT_TYPES.put("mp3", Set.of("audio/mpeg", "audio/mp3"));
        CONTENT_TYPES.put("wav", Set.of("audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave"));
        CONTENT_TYPES.put("aac", Set.of("audio/aac", "audio/x-aac", "audio/aacp"));
        CONTENT_TYPES.put("mp4", Set.of("video/mp4"));
        CONTENT_TYPES.put("pdf", Set.of("application/pdf"));
    }

    private GsAttachmentRules() {
    }

    /**
     * 题目允许的规范扩展名（白名单与题目设置的交集，按白名单顺序）
     *
     * @param kind    题型
     * @param setting 题目设置的格式，可空
     */
    public static List<String> allowedFormats(String kind, List<?> setting) {
        List<String> white = WHITELIST.get(kind);
        if (white == null) {
            return List.of();
        }
        if (setting == null || setting.isEmpty()) {
            return white;
        }
        Set<String> chosen = new java.util.HashSet<>();
        for (Object o : setting) {
            if (o != null) {
                chosen.add(canonicalExt(String.valueOf(o)));
            }
        }
        List<String> result = new ArrayList<>();
        for (String f : white) {
            if (chosen.contains(f)) {
                result.add(f);
            }
        }
        return result;
    }

    /**
     * 下发给前端的 accept：规范扩展名，jpg 同时带上 jpeg
     */
    public static List<String> acceptList(String kind, List<?> setting) {
        List<String> out = new ArrayList<>();
        for (String f : allowedFormats(kind, setting)) {
            out.add(f);
            if ("jpg".equals(f)) {
                out.add("jpeg");
            }
        }
        return out;
    }

    /**
     * 每题附件数量上限：题目设置了 {@code gs.max}（至少 1）就用它，否则 {@value #DEFAULT_MAX_COUNT}
     */
    public static int maxCount(Object maxSetting) {
        if (maxSetting instanceof Number n && n.intValue() >= 1) {
            return n.intValue();
        }
        return DEFAULT_MAX_COUNT;
    }

    /**
     * 初始化时校验文件名、内容类型、大小，返回规范扩展名
     */
    public static String validateInit(String kind, List<?> setting, String fileName, String contentType, Long fileSize) {
        List<String> allowed = allowedFormats(kind, setting);
        if (allowed.isEmpty()) {
            throw new ServiceException("题目格式设置有误，不能上传");
        }
        if (fileName == null || fileName.isBlank()) {
            throw new ServiceException("文件名不能为空");
        }
        String ext = extension(fileName);
        if (ext == null || !allowed.contains(ext)) {
            throw new ServiceException("文件格式不支持，仅支持：" + String.join("、", allowed));
        }
        String type = baseType(contentType);
        if (type == null || !CONTENT_TYPES.get(ext).contains(type)) {
            throw new ServiceException("文件类型与扩展名不一致");
        }
        if (fileSize == null || fileSize <= 0) {
            throw new ServiceException("文件不能为空");
        }
        if (fileSize > MAX_FILE_SIZE) {
            throw new ServiceException("文件不能超过 2 GB");
        }
        return ext;
    }

    /** 规范扩展名：取最后一个点之后，小写，jpeg 归为 jpg；没有扩展名返回 null */
    public static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return null;
        }
        return canonicalExt(fileName.substring(dot + 1));
    }

    private static String canonicalExt(String ext) {
        String e = ext.trim().toLowerCase(Locale.ROOT);
        if (e.startsWith(".")) {
            e = e.substring(1);
        }
        return "jpeg".equals(e) ? "jpg" : e;
    }

    private static String baseType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        int semi = contentType.indexOf(';');
        return (semi < 0 ? contentType : contentType.substring(0, semi)).trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 文件头是否与规范扩展名一致。
     * JPG FFD8FF；PNG 89504E47；MP3 为 ID3 或帧同步（FFEx、FFFx 且层标志不为 00，以便与 AAC 区分）；
     * WAV 为 RIFF....WAVE；AAC 为 FFF1、FFF9 或 MP4 容器（第 5 到 8 字节为 ftyp）；MP4 第 5 到 8 字节为 ftyp；PDF 为 %PDF
     */
    public static boolean matchesHeader(String ext, byte[] h) {
        if (ext == null || h == null) {
            return false;
        }
        return switch (ext) {
            case "jpg" -> h.length >= 3 && u(h, 0) == 0xFF && u(h, 1) == 0xD8 && u(h, 2) == 0xFF;
            case "png" -> h.length >= 4 && u(h, 0) == 0x89 && u(h, 1) == 0x50 && u(h, 2) == 0x4E && u(h, 3) == 0x47;
            case "mp3" -> startsWith(h, 0, "ID3")
                || (h.length >= 2 && u(h, 0) == 0xFF && (u(h, 1) & 0xE0) == 0xE0 && ((u(h, 1) >> 1) & 0x03) != 0);
            case "wav" -> startsWith(h, 0, "RIFF") && startsWith(h, 8, "WAVE");
            case "aac" -> (h.length >= 2 && u(h, 0) == 0xFF && (u(h, 1) == 0xF1 || u(h, 1) == 0xF9))
                || startsWith(h, 4, "ftyp");
            case "mp4" -> startsWith(h, 4, "ftyp");
            case "pdf" -> startsWith(h, 0, "%PDF");
            default -> false;
        };
    }

    private static int u(byte[] b, int i) {
        return b[i] & 0xFF;
    }

    private static boolean startsWith(byte[] h, int offset, String ascii) {
        if (h.length < offset + ascii.length()) {
            return false;
        }
        for (int i = 0; i < ascii.length(); i++) {
            if (h[offset + i] != (byte) ascii.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
