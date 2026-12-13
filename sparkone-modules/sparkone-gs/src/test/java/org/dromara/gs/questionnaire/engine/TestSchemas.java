package org.dromara.gs.questionnaire.engine;

import tools.jackson.databind.JsonNode;

/**
 * 测试用的结构构造
 */
final class TestSchemas {

    private TestSchemas() {
    }

    static JsonNode json(String s) {
        return QuestionnaireJson.read(s);
    }

    /** 单选题 JSON，选项 o1 分 10、o2 分 0 */
    static String single(String field, String gsExtra) {
        return "{\"type\":\"radio\",\"field\":\"" + field + "\",\"title\":\"题" + field + "\",\"options\":["
            + "{\"label\":\"是\",\"value\":\"o1\",\"score\":10},{\"label\":\"否\",\"value\":\"o2\",\"score\":0}],"
            + "\"gs\":{\"kind\":\"single\"" + (gsExtra.isEmpty() ? "" : "," + gsExtra) + "}}";
    }

    static String text(String field, String gsExtra) {
        return "{\"type\":\"input\",\"field\":\"" + field + "\",\"title\":\"题" + field + "\","
            + "\"gs\":{\"kind\":\"text\"" + (gsExtra.isEmpty() ? "" : "," + gsExtra) + "}}";
    }

    static String module(String field, String... questions) {
        return "{\"type\":\"gsModule\",\"field\":\"" + field + "\",\"title\":\"模块\",\"children\":["
            + String.join(",", questions) + "]}";
    }

    static QuestionnaireSchema schema(String... modules) {
        return QuestionnaireSchemaParser.parse(json("[" + String.join(",", modules) + "]"));
    }
}
