package org.dromara.gs.questionnaire.engine;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;

/**
 * 访问员渲染结构过滤（白名单）：去掉对访问员隐藏的题，只保留渲染需要的字段，其余一律丢弃，
 * 新增的内部字段默认不会泄露。不修改入参。
 * <ul>
 * <li>模块节点只保留：{@code type、field、title、children}，以及展示用的 {@code props.title}</li>
 * <li>题目节点只保留：{@code type、field、title、info、props、options、optionsTo、gs}</li>
 * <li>{@code options} 每项只保留 {@code label、value}</li>
 * <li>{@code props} 整体保留（form-create 渲染需要），但递归删除其中任何 score、weight、scoreSource、
 * hiddenFromClient、hiddenFromVisitor 键；{@code props.options} 的每项同样只保留 label、value</li>
 * <li>{@code gs} 块只保留：{@code kind、required、jumps、max、min、precision、attachmentFormats、maxRating、transcribe}</li>
 * </ul>
 * 跳转目标若是被删掉的隐藏题，改指向其后第一道保留的题；后面没有保留的题时改为 {@link #END}（跳到末尾）。
 * 一个模块的题全被删光时，该模块也去掉。
 *
 * @author jin
 */
public final class VisitorRenderFilter {

    /** 跳转目标：问卷末尾 */
    public static final String END = QuestionnaireSchema.END;

    private static final java.util.Set<String> MODULE_KEYS = java.util.Set.of("type", "field", "title");
    private static final java.util.Set<String> QUESTION_KEYS =
        java.util.Set.of("type", "field", "title", "info", "optionsTo");
    private static final java.util.Set<String> GS_KEYS = java.util.Set.of("kind", "required", "max", "min",
        "precision", "attachmentFormats", "maxRating", "transcribe");
    private static final java.util.Set<String> INTERNAL_KEYS = java.util.Set.of("score", "weight", "scoreSource",
        "hiddenFromClient", "hiddenFromVisitor");

    private VisitorRenderFilter() {
    }

    public static ArrayNode filter(JsonNode renderSchema) {
        // 全局顺序里的 field，以及哪些被保留
        List<String> order = new ArrayList<>();
        List<String> kept = new ArrayList<>();
        for (JsonNode m : renderSchema) {
            for (JsonNode q : m.path("children")) {
                String f = q.path("field").asString("");
                order.add(f);
                if (!hidden(q)) {
                    kept.add(f);
                }
            }
        }
        ArrayNode out = JsonNodeFactory.instance.arrayNode();
        for (JsonNode m : renderSchema) {
            JsonNode children = m.path("children");
            ArrayNode newChildren = JsonNodeFactory.instance.arrayNode();
            for (JsonNode q : children) {
                if (!hidden(q)) {
                    newChildren.add(cleanQuestion(q, order, kept));
                }
            }
            if (children.size() > 0 && newChildren.isEmpty()) {
                continue;
            }
            ObjectNode mc = JsonNodeFactory.instance.objectNode();
            for (String k : MODULE_KEYS) {
                if (m.has(k)) {
                    mc.set(k, m.get(k).deepCopy());
                }
            }
            if (m.path("props").has("title")) {
                mc.putObject("props").set("title", m.path("props").get("title").deepCopy());
            }
            mc.set("children", newChildren);
            out.add(mc);
        }
        return out;
    }

    private static boolean hidden(JsonNode q) {
        return q.path("gs").path("hiddenFromVisitor").asBoolean(false);
    }

    private static ObjectNode cleanQuestion(JsonNode q, List<String> order, List<String> kept) {
        ObjectNode c = JsonNodeFactory.instance.objectNode();
        for (String k : QUESTION_KEYS) {
            if (q.has(k)) {
                c.set(k, q.get(k).deepCopy());
            }
        }
        if (q.get("options") instanceof ArrayNode options) {
            c.set("options", labelValueOnly(options));
        }
        if (q.get("props") instanceof ObjectNode props) {
            ObjectNode p = (ObjectNode) stripInternal(props);
            if (p.get("options") instanceof ArrayNode po) {
                p.set("options", labelValueOnly(po));
            }
            c.set("props", p);
        }
        if (q.get("gs") instanceof ObjectNode src) {
            ObjectNode gs = JsonNodeFactory.instance.objectNode();
            for (String k : GS_KEYS) {
                if (src.has(k)) {
                    gs.set(k, src.get(k).deepCopy());
                }
            }
            if (src.get("jumps") instanceof ObjectNode srcJumps) {
                ObjectNode jumps = JsonNodeFactory.instance.objectNode();
                for (var e : srcJumps.properties()) {
                    String target = e.getValue().asString("");
                    jumps.put(e.getKey(), !kept.contains(target) && order.contains(target)
                        ? nextKept(target, order, kept) : target);
                }
                gs.set("jumps", jumps);
            }
            c.set("gs", gs);
        }
        return c;
    }

    /** 选项只保留 label、value */
    private static ArrayNode labelValueOnly(ArrayNode options) {
        ArrayNode out = JsonNodeFactory.instance.arrayNode();
        for (JsonNode o : options) {
            if (o instanceof ObjectNode on) {
                ObjectNode n = JsonNodeFactory.instance.objectNode();
                for (String k : new String[] {"label", "value"}) {
                    if (on.has(k)) {
                        n.set(k, on.get(k).deepCopy());
                    }
                }
                out.add(n);
            } else {
                out.add(o.deepCopy());
            }
        }
        return out;
    }

    /** 递归删除内部字段键 */
    private static JsonNode stripInternal(JsonNode node) {
        if (node instanceof ObjectNode on) {
            ObjectNode out = JsonNodeFactory.instance.objectNode();
            for (var e : on.properties()) {
                if (!INTERNAL_KEYS.contains(e.getKey())) {
                    out.set(e.getKey(), stripInternal(e.getValue()));
                }
            }
            return out;
        }
        if (node instanceof ArrayNode an) {
            ArrayNode out = JsonNodeFactory.instance.arrayNode();
            for (JsonNode n : an) {
                out.add(stripInternal(n));
            }
            return out;
        }
        return node.deepCopy();
    }

    private static String nextKept(String target, List<String> order, List<String> kept) {
        for (int i = order.indexOf(target) + 1; i < order.size(); i++) {
            if (kept.contains(order.get(i))) {
                return order.get(i);
            }
        }
        return END;
    }
}
