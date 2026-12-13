package org.dromara.gs.questionnaire.engine;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 问卷 JSON 读写与草稿哈希，不依赖 Spring
 *
 * @author jin
 */
public final class QuestionnaireJson {

    public static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private QuestionnaireJson() {
    }

    /** 对象转紧凑 JSON 文本 */
    public static String write(Object o) {
        return MAPPER.writeValueAsString(o);
    }

    /** 文本转树，空文本返回 null */
    public static JsonNode read(String json) {
        return json == null || json.isBlank() ? null : MAPPER.readTree(json);
    }

    /** 草稿内容哈希：紧凑 JSON 文本的 SHA-256 */
    public static String hash(JsonNode schema) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(write(schema).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
