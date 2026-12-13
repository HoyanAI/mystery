package org.dromara.gs.questionnaire.engine;

/**
 * 问卷结构无法解析（类型错误等），消息为带位置的中文说明
 *
 * @author jin
 */
public class SchemaParseException extends RuntimeException {

    public SchemaParseException(String message) {
        super(message);
    }
}
