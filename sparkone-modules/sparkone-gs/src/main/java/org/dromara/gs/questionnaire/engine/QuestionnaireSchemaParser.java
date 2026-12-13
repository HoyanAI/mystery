package org.dromara.gs.questionnaire.engine;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 从 form-create 规则数组解析问卷结构。只认 gs 块，不依赖 form-create 的组件细节。
 * 类型错误（不是数组、不是对象、children 不是数组等）抛 {@link SchemaParseException}；
 * 规则类问题（前缀、重复、kind 不合法、模块嵌套、顶层不是模块）收集到 {@link QuestionnaireSchema#problems()}。
 *
 * @author jin
 */
public final class QuestionnaireSchemaParser {

    /** field 最大长度 */
    static final int MAX_FIELD = 64;
    /** 模块与题目标题最大长度（题目标题列是 text，放宽到 2000） */
    static final int MAX_MODULE_TITLE = 200;
    static final int MAX_QUESTION_TITLE = 2000;
    /** score、weight 的上限（含），最多 2 位小数 */
    static final BigDecimal MAX_NUMBER = BigDecimal.valueOf(10000);

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private QuestionnaireSchemaParser() {
    }

    /** 从 JSON 文本解析 */
    public static QuestionnaireSchema parse(String json) {
        if (json == null || json.isBlank()) {
            throw new SchemaParseException("问卷结构为空");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (RuntimeException e) {
            throw new SchemaParseException("问卷结构不是合法的 JSON");
        }
        return parse(root);
    }

    /** 从 JSON 树解析 */
    public static QuestionnaireSchema parse(JsonNode root) {
        if (root == null || !root.isArray()) {
            throw new SchemaParseException("问卷结构必须是规则数组");
        }
        List<String> problems = new ArrayList<>();
        List<QuestionnaireSchema.Module> modules = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int mi = 0;
        for (JsonNode node : root) {
            mi++;
            String top = "第 " + mi + " 个顶层元素";
            if (!node.isObject()) {
                throw new SchemaParseException(top + "不是对象");
            }
            if (!"gsModule".equals(text(node, "type"))) {
                problems.add(top + "的 type 必须是 gsModule，题目只能放在模块里");
                continue;
            }
            QuestionnaireSchema.Module m = new QuestionnaireSchema.Module();
            m.key = text(node, "field");
            m.title = text(node, "title");
            m.where = "第 " + mi + " 个模块" + (m.title == null ? "" : "「" + m.title + "」");
            checkLength(m.title, MAX_MODULE_TITLE, m.where + "的标题");
            checkKey(m.key, "m_", m.where, "模块", seen, problems);
            JsonNode children = node.get("children");
            if (children != null && !children.isNull() && !children.isArray()) {
                throw new SchemaParseException(m.where + "的 children 必须是数组");
            }
            int qi = 0;
            if (children != null) {
                for (JsonNode c : children) {
                    qi++;
                    String where = m.where + "第 " + qi + " 题";
                    if (!c.isObject()) {
                        throw new SchemaParseException(where + "不是对象");
                    }
                    if ("gsModule".equals(text(c, "type"))) {
                        problems.add(where + "是模块，模块不能嵌套");
                        continue;
                    }
                    QuestionnaireSchema.Question q = parseQuestion(c, m, where, seen, problems);
                    if (q != null) {
                        m.questions.add(q);
                    }
                }
            }
            modules.add(m);
        }
        return new QuestionnaireSchema(modules, problems);
    }

    private static QuestionnaireSchema.Question parseQuestion(JsonNode c, QuestionnaireSchema.Module m, String where,
                                                              Set<String> seen, List<String> problems) {
        QuestionnaireSchema.Question q = new QuestionnaireSchema.Question();
        q.key = text(c, "field");
        q.title = text(c, "title");
        q.moduleKey = m.key;
        q.where = where + (q.title == null ? "" : "「" + q.title + "」");
        checkLength(q.title, MAX_QUESTION_TITLE, q.where + "的标题");
        checkKey(q.key, "q_", q.where, "题目", seen, problems);
        JsonNode gs = c.get("gs");
        if (gs == null || gs.isNull()) {
            problems.add(q.where + "缺少 gs 块");
            return null;
        }
        if (!gs.isObject()) {
            throw new SchemaParseException(q.where + "的 gs 必须是对象");
        }
        q.kind = text(gs, "kind");
        if (q.kind == null || !QuestionnaireSchema.KINDS.contains(q.kind)) {
            problems.add(q.where + "的题型 kind 不合法：" + q.kind);
        }
        q.score = decimal(gs, "score", BigDecimal.ZERO, q.where);
        q.weight = decimal(gs, "weight", BigDecimal.ONE, q.where);
        q.maxRating = maxRating(gs, q.where);
        q.required = bool(gs, "required", q.where);
        q.hiddenFromVisitor = bool(gs, "hiddenFromVisitor", q.where);
        q.hiddenFromClient = bool(gs, "hiddenFromClient", q.where);
        q.transcribe = bool(gs, "transcribe", q.where);
        q.scoreSource = text(gs, "scoreSource");
        for (String k : new String[] {"attachmentFormats", "min", "max", "precision"}) {
            JsonNode v = gs.get(k);
            if (v != null && !v.isNull()) {
                q.extra.put(k, MAPPER.convertValue(v, Object.class));
            }
        }
        JsonNode jumps = gs.get("jumps");
        if (jumps != null && !jumps.isNull()) {
            if (!jumps.isObject()) {
                throw new SchemaParseException(q.where + "的 jumps 必须是对象");
            }
            for (var e : jumps.properties()) {
                if (!e.getValue().isString()) {
                    throw new SchemaParseException(q.where + "的跳转目标必须是题目标识字符串");
                }
                q.jumps.put(e.getKey(), e.getValue().stringValue());
            }
        }
        JsonNode options = c.get("options");
        if (options != null && !options.isNull()) {
            if (!options.isArray()) {
                throw new SchemaParseException(q.where + "的 options 必须是数组");
            }
            int oi = 0;
            for (JsonNode o : options) {
                oi++;
                if (!o.isObject()) {
                    throw new SchemaParseException(q.where + "第 " + oi + " 个选项不是对象");
                }
                JsonNode v = o.get("value");
                String value = v == null || v.isNull() ? null
                    : (v.isString() ? v.stringValue() : v.isNumber() ? AnswerValues.normalizeNumber(v.decimalValue()) : v.toString());
                q.options.add(new QuestionnaireSchema.Option(text(o, "label"), value,
                    decimal(o, "score", BigDecimal.ZERO, q.where + "第 " + oi + " 个选项")));
            }
        }
        return q;
    }

    private static void checkKey(String key, String prefix, String where, String what, Set<String> seen, List<String> problems) {
        if (key == null || key.isBlank()) {
            problems.add(where + "缺少 field 标识");
        } else if (key.length() > MAX_FIELD) {
            throw new SchemaParseException(where + "的 field 超过 " + MAX_FIELD + " 个字符");
        } else if (!key.startsWith(prefix)) {
            problems.add(where + "的" + what + "标识 " + key + " 必须以 " + prefix + " 开头");
        } else if (!seen.add(key)) {
            problems.add(where + "的标识 " + key + " 重复");
        }
    }

    private static String text(JsonNode n, String name) {
        JsonNode v = n.get(name);
        if (v == null || v.isNull()) {
            return null;
        }
        if (!v.isString()) {
            throw new SchemaParseException(name + " 必须是字符串");
        }
        return v.stringValue();
    }

    private static void checkLength(String v, int max, String what) {
        if (v != null && v.length() > max) {
            throw new SchemaParseException(what + "超过 " + max + " 个字符");
        }
    }

    /** 读取十进制数：取 JSON 数值的十进制文本，范围 [-10000, 10000]，最多 2 位小数 */
    private static BigDecimal decimal(JsonNode n, String name, BigDecimal def, String where) {
        JsonNode v = n.get(name);
        if (v == null || v.isNull()) {
            return def;
        }
        if (!v.isNumber()) {
            throw new SchemaParseException(where + "的 " + name + " 必须是数字");
        }
        BigDecimal d = v.decimalValue();
        if (d.abs().compareTo(MAX_NUMBER) > 0) {
            throw new SchemaParseException(where + "的 " + name + " 超出范围，绝对值不能大于 " + MAX_NUMBER.toPlainString());
        }
        if (d.stripTrailingZeros().scale() > 2) {
            throw new SchemaParseException(where + "的 " + name + " 最多 2 位小数");
        }
        return d;
    }

    private static int maxRating(JsonNode gs, String where) {
        JsonNode v = gs.get("maxRating");
        if (v == null || v.isNull()) {
            return 5;
        }
        if (!v.isIntegralNumber() || v.intValue() < 1 || v.intValue() > 1000) {
            throw new SchemaParseException(where + "的 maxRating 必须是 1 到 1000 的整数");
        }
        return v.intValue();
    }

    private static boolean bool(JsonNode n, String name, String where) {
        JsonNode v = n.get(name);
        if (v == null || v.isNull()) {
            return false;
        }
        if (!v.isBoolean()) {
            throw new SchemaParseException(where + "的 " + name + " 必须是布尔值");
        }
        return v.booleanValue();
    }
}
