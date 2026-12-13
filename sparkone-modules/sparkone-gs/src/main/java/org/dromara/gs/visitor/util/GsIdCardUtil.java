package org.dromara.gs.visitor.util;

import cn.hutool.core.util.IdcardUtil;
import cn.hutool.crypto.SecureUtil;

import java.util.Locale;

/**
 * 身份证号规范化与哈希。哈希用于判重和黑名单匹配（密文不便查询）
 *
 * @author jin
 */
public final class GsIdCardUtil {

    private GsIdCardUtil() {
    }

    /**
     * 规范化：去掉所有空白，末位 x 转大写。null 返回 null
     */
    public static String normalize(String idCard) {
        if (idCard == null) {
            return null;
        }
        return idCard.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    /**
     * 是否合法的 18 位身份证号（先规范化）
     */
    public static boolean isValid(String idCard) {
        String normalized = normalize(idCard);
        return normalized != null && IdcardUtil.isValidCard18(normalized);
    }

    /**
     * 规范化后做 HMAC-SHA256，返回小写十六进制
     */
    public static String hash(String key, String idCard) {
        return SecureUtil.hmacSha256(key).digestHex(normalize(idCard));
    }
}
