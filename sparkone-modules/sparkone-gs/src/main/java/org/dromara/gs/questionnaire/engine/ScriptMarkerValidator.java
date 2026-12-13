package org.dromara.gs.questionnaire.engine;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 脚本标记校验：问卷结构里不允许出现可执行脚本（05 方案 3.6）。返回命中的路径，空列表表示干净。
 *
 * @author jin
 */
public final class ScriptMarkerValidator {

    /** 禁止出现的对象键 */
    private static final Set<String> FORBIDDEN_KEYS = Set.of("on", "emit", "nativeEmit", "inject", "hook",
        "computed", "effect", "update", "link", "control", "domProps", "innerHTML", "v-html");

    /**
     * 允许的组件类型白名单：规则元素（顶层与 children 里的对象）的 type 只能是这些，其余一律拒绝。
     * B6 设计器新增或改名组件时，必须同步把新的 type 加进这里，否则保存草稿会被拒绝。
     */
    public static final Set<String> ALLOWED_TYPES = Set.of("gsModule", "radio", "checkbox", "input", "textarea",
        "stepper", "inputNumber", "rate", "slider", "datePicker", "timePicker", "gsAttachment");

    /** 禁止出现在字符串值里的子串（小写比较） */
    private static final List<String> FORBIDDEN_TEXT = List.of("[[form-create-prefix-", "$fn:", "$fnx:", "<script", "javascript:");

    private static final Pattern SPACES = Pattern.compile("[\\s\\u0000-\\u001f]");

    private static final List<Pattern> FORBIDDEN_PATTERNS = List.of(
        Pattern.compile("function\\s*\\(", Pattern.CASE_INSENSITIVE),
        Pattern.compile("=>\\s*\\{", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bon[a-z]+\\s*=", Pattern.CASE_INSENSITIVE));

    private ScriptMarkerValidator() {
    }

    /**
     * @param root 问卷结构
     * @return 命中位置，形如 {@code $[0].children[1].on}（键命中）或 {@code $[0].title}（值命中）
     */
    public static List<String> validate(JsonNode root) {
        List<String> hits = new ArrayList<>();
        walk(root, "$", hits, true);
        return hits;
    }

    /**
     * @param ruleLevel 当前节点是否是规则元素列表（顶层数组、children 数组），其下的对象要查 type 白名单
     */
    private static void walk(JsonNode node, String path, List<String> hits, boolean ruleLevel) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            JsonNode type = node.get("type");
            if (ruleLevel && type != null && !(type.isString() && ALLOWED_TYPES.contains(type.stringValue()))) {
                hits.add(path + ".type");
            }
            for (var e : node.properties()) {
                String p = path + "." + e.getKey();
                if (FORBIDDEN_KEYS.contains(e.getKey())) {
                    hits.add(p);
                }
                walk(e.getValue(), p, hits, false);
            }
        } else if (node.isArray()) {
            // 顶层数组与 children 数组里的对象是规则元素
            boolean rules = ruleLevel || path.endsWith(".children");
            int i = 0;
            for (JsonNode c : node) {
                walk(c, path + "[" + i++ + "]", hits, rules);
            }
        } else if (node.isString() && hasScript(node.stringValue())) {
            hits.add(path);
        }
    }

    static boolean hasScript(String s) {
        String lower = s.toLowerCase(Locale.ROOT);
        // 去掉空白与控制字符后再查，挡住 "java\tscript:" 这类拆写
        String squeezed = SPACES.matcher(lower).replaceAll("");
        for (String t : FORBIDDEN_TEXT) {
            if (lower.contains(t) || squeezed.contains(t)) {
                return true;
            }
        }
        for (Pattern p : FORBIDDEN_PATTERNS) {
            if (p.matcher(s).find()) {
                return true;
            }
        }
        return false;
    }
}
