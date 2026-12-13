package org.dromara.gs.questionnaire.engine;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;

/**
 * 访问员渲染结构过滤：去掉对访问员隐藏的题，去掉选项 score、gs.score、gs.weight、gs.scoreSource、gs.hiddenFromClient。
 * 不修改入参。跳转目标若是被删掉的隐藏题，改指向其后第一道保留的题；后面没有保留的题时改为 {@link #END}（跳到末尾）。
 * 一个模块的题全被删光时，该模块也去掉。
 *
 * @author jin
 */
public final class VisitorRenderFilter {

    /** 跳转目标：问卷末尾 */
    public static final String END = QuestionnaireSchema.END;

    private VisitorRenderFilter() {
    }

    public static ArrayNode filter(JsonNode renderSchema) {
        // 全局顺序里的 field，以及哪些被删除
        List<String> order = new ArrayList<>();
        List<String> kept = new ArrayList<>();
        for (JsonNode m : renderSchema) {
            for (JsonNode q : m.path("children")) {
                String f = q.path("field").asString("");
                order.add(f);
                if (!q.path("gs").path("hiddenFromVisitor").asBoolean(false)) {
                    kept.add(f);
                }
            }
        }
        ArrayNode out = JsonNodeFactory.instance.arrayNode();
        for (JsonNode m : renderSchema) {
            ObjectNode mc = (ObjectNode) m.deepCopy();
            JsonNode children = m.path("children");
            ArrayNode newChildren = JsonNodeFactory.instance.arrayNode();
            for (JsonNode q : children) {
                if (q.path("gs").path("hiddenFromVisitor").asBoolean(false)) {
                    continue;
                }
                newChildren.add(cleanQuestion(q, order, kept));
            }
            if (children.size() > 0 && newChildren.isEmpty()) {
                continue;
            }
            mc.set("children", newChildren);
            out.add(mc);
        }
        return out;
    }

    private static ObjectNode cleanQuestion(JsonNode q, List<String> order, List<String> kept) {
        ObjectNode c = (ObjectNode) q.deepCopy();
        JsonNode options = c.get("options");
        if (options != null && options.isArray()) {
            for (JsonNode o : options) {
                if (o instanceof ObjectNode on) {
                    on.remove("score");
                }
            }
        }
        if (c.get("gs") instanceof ObjectNode gs) {
            gs.remove("score");
            gs.remove("weight");
            gs.remove("scoreSource");
            gs.remove("hiddenFromClient");
            if (gs.get("jumps") instanceof ObjectNode jumps) {
                for (var e : new ArrayList<>(jumps.properties())) {
                    String target = e.getValue().asString("");
                    if (!kept.contains(target) && order.contains(target)) {
                        jumps.put(e.getKey(), nextKept(target, order, kept));
                    }
                }
            }
        }
        return c;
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
