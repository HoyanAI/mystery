package org.dromara.common.core.utils.sql;

import cn.hutool.core.exceptions.UtilException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.dromara.common.core.utils.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * sql操作工具类
 *
 * @author ruoyi
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class SqlUtil {

    /**
     * 定义常用的 sql关键字
     */
    public static final String SQL_REGEX = "\u000B|%0A|and |extractvalue|updatexml|sleep|information_schema|exec |insert |select |delete |update |drop |count |chr |mid |master |truncate |char |declare |or |union |like |+|/*|user()";

    /**
     * 末尾带空格的关键字（and、select 等）按"单词 + 空格"匹配，避免 creator、android 之类被误伤；
     * 其余关键字（sleep、updatexml、information_schema、+、/* 等）按子串匹配。
     */
    private static final Pattern[] WORD_KEYWORD_PATTERNS;
    private static final String[] SUBSTRING_KEYWORDS;

    static {
        List<Pattern> words = new ArrayList<>();
        List<String> subs = new ArrayList<>();
        for (String keyword : SQL_REGEX.split("\\|")) {
            String k = keyword.toLowerCase(Locale.ROOT);
            if (k.endsWith(" ")) {
                words.add(Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(k.trim()) + " "));
            } else {
                subs.add(k);
            }
        }
        WORD_KEYWORD_PATTERNS = words.toArray(new Pattern[0]);
        SUBSTRING_KEYWORDS = subs.toArray(new String[0]);
    }

    /**
     * 仅支持字母、数字、下划线、空格、逗号、小数点（支持多个字段排序）
     */
    public static final String SQL_PATTERN = "[a-zA-Z0-9_\\ \\,\\.]+";

    /**
     * 检查字符，防止注入绕过
     */
    public static String escapeOrderBySql(String value) {
        if (StringUtils.isNotEmpty(value) && !isValidOrderBySql(value)) {
            throw new IllegalArgumentException("参数不符合规范，不能进行查询");
        }
        return value;
    }

    /**
     * 验证 order by 语法是否符合规范
     */
    public static boolean isValidOrderBySql(String value) {
        return value.matches(SQL_PATTERN);
    }

    /**
     * SQL关键字检查
     * <p>
     * 1. 含单引号直接拒绝；
     * 2. 忽略大小写；
     * 3. 把连续空白（含制表符、换行、全角空格）折叠为单个空格后再匹配，
     * 所以 "and\t1=1"、"SELECT   x" 都能识别。上游是先删掉全部空白再匹配，
     * 会让 "and "、"select " 这类带空格的关键字永远匹配不到，并且改成了区分大小写。
     *
     * @throws UtilException 命中时抛出
     */
    public static void filterKeyword(String value) {
        if (StringUtils.isEmpty(value)) {
            return;
        }
        if (value.indexOf('\'') > -1) {
            throw new UtilException("请求参数包含非法字符【'】，已禁止执行");
        }
        String lower = value.toLowerCase(Locale.ROOT);
        // 控制字符（\u000B）、%0A 要在折叠空白之前按原样识别
        for (String keyword : SUBSTRING_KEYWORDS) {
            if (lower.contains(keyword)) {
                throw new UtilException("请求参数包含敏感关键词，可能存在安全风险");
            }
        }
        String collapsed = lower.replaceAll("[\\p{Z}\\s]+", " ");
        for (Pattern pattern : WORD_KEYWORD_PATTERNS) {
            if (pattern.matcher(collapsed).find()) {
                throw new UtilException("请求参数包含敏感关键词，可能存在安全风险");
            }
        }
    }
}
