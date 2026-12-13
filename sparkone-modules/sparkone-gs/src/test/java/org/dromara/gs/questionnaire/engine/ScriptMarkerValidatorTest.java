package org.dromara.gs.questionnaire.engine;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 脚本标记校验
 */
@Tag("dev")
@Tag("prod")
class ScriptMarkerValidatorTest {

    private static List<String> hits(String json) {
        return ScriptMarkerValidator.validate(TestSchemas.json(json));
    }

    @Test
    void cleanSchemaPasses() {
        assertEquals(List.of(), ScriptMarkerValidator.validate(TestSchemas.json(
            "[" + TestSchemas.module("m_1", TestSchemas.single("q_a", "\"score\":10")) + "]")));
    }

    @Test
    void normalTextMentioningFunctionIsNotBlocked() {
        assertEquals(List.of(), hits("[{\"title\":\"function 键是否可用\"}]"));
        assertEquals(List.of(), hits("[{\"title\":\"收银台的功能是否正常\"}]"));
        assertEquals(List.of(), hits("[{\"title\":\"Function of the store\"}]"));
        assertEquals(List.of(), hits("[{\"title\":\"on time? 是否准时\"}]"));
        assertEquals(List.of(), hits("[{\"title\":\"员工是否在岗 (on duty)\"}]"));
        assertEquals(List.of(), hits("[{\"title\":\"价格 a=b 是否一致\"}]"));
    }

    @Test
    void forbiddenKeysHit() {
        for (String k : List.of("on", "emit", "nativeEmit", "inject", "hook", "computed", "effect", "update", "link", "control")) {
            List<String> h = hits("[{\"props\":{\"" + k + "\":1}}]");
            assertEquals(List.of("$[0].props." + k), h, k);
        }
    }

    @Test
    void forbiddenKeyDeepInChildren() {
        assertEquals(List.of("$[0].children[1].on"), hits("[{\"children\":[{},{\"on\":{}}]}]"));
    }

    @Test
    void forbiddenTextHit() {
        String[] bad = {"[[FORM-CREATE-PREFIX-abc]]", "$FN:function(){}", "$FNX:x", "<script>alert(1)</script>", "<SCRIPT src=x>",
            "javascript:alert(1)", "JavaScript:void(0)", "function (a) { return 1 }", "function(){}", "(x) => { y }", "x=>{y}",
            "<img onerror=alert(1)>", "onclick = go()", "ONLOAD=x"};
        for (String b : bad) {
            String json = "[{\"title\":" + QuestionnaireJson.write(b) + "}]";
            assertEquals(List.of("$[0].title"), hits(json), b);
        }
    }

    @Test
    void reportsEveryHitWithPath() {
        List<String> h = hits("[{\"a\":\"<script>\",\"b\":[{\"hook\":1},\"javascript:x\"]}]");
        assertEquals(List.of("$[0].a", "$[0].b[0].hook", "$[0].b[1]"), h);
        assertTrue(ScriptMarkerValidator.validate((JsonNode) TestSchemas.json("[]")).isEmpty());
    }

    @Test
    void obfuscatedJavascriptSchemeIsCaught() {
        for (String b : new String[] {"java\tscript:alert(1)", "java script:x", "j a v a s c r i p t :x", "java\u0001script:x", "java\nscript:x"}) {
            String json = "[{\"title\":" + QuestionnaireJson.write(b) + "}]";
            assertEquals(List.of("$[0].title"), hits(json), b);
        }
    }

    @Test
    void newForbiddenKeys() {
        for (String k : List.of("domProps", "innerHTML", "v-html")) {
            assertEquals(List.of("$[0].props." + k), hits("[{\"props\":{\"" + k + "\":\"x\"}}]"), k);
        }
    }

    @Test
    void componentTypeWhitelist() {
        for (String t : ScriptMarkerValidator.ALLOWED_TYPES) {
            assertEquals(List.of(), hits("[{\"type\":\"" + t + "\",\"children\":[{\"type\":\"" + t + "\"}]}]"), t);
        }
        assertEquals(List.of("$[0].type"), hits("[{\"type\":\"el-input\"}]"));
        assertEquals(List.of("$[0].children[1].type"), hits("[{\"type\":\"gsModule\",\"children\":[{\"type\":\"input\"},{\"type\":\"script\"}]}]"));
        assertEquals(List.of("$[0].type"), hits("[{\"type\":5}]"));
        // props 里的 type（例如 input 的 type=digit）不是组件类型，不查
        assertEquals(List.of(), hits("[{\"type\":\"input\",\"props\":{\"type\":\"digit\"}}]"));
        // 文本子节点（字符串）不是规则元素
        assertEquals(List.of(), hits("[{\"type\":\"input\",\"children\":[\"文字\"]}]"));
    }
}
