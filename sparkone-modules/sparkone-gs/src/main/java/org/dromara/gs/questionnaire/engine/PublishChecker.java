package org.dromara.gs.questionnaire.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 发布检查：返回全部问题，不在第一个问题处中断。
 *
 * @author jin
 */
public final class PublishChecker {

    private PublishChecker() {
    }

    /**
     * 只查结构与跳转规则（试填使用）
     */
    public static List<String> checkStructure(QuestionnaireSchema schema) {
        List<String> r = new ArrayList<>(schema.problems());
        if (schema.questions().isEmpty()) {
            r.add("问卷至少需要一个模块和一道题");
        }
        r.addAll(checkOptionCounts(schema));
        checkQuestions(schema, r);
        checkJumps(schema, r);
        return r;
    }

    /**
     * 完整发布检查
     *
     * @param publishedKinds 已发布版本里出现过的 field -> kind，可为空
     * @param trialPassed    草稿在最近一次修改后是否试填通过
     */
    public static List<String> check(QuestionnaireSchema schema, Map<String, String> publishedKinds, boolean trialPassed) {
        List<String> r = checkStructure(schema);
        if (publishedKinds != null) {
            for (QuestionnaireSchema.Question q : schema.questions()) {
                String old = publishedKinds.get(q.key);
                if (old != null && q.kind != null && !old.equals(q.kind)) {
                    r.add(q.where + "的题型由已发布版本里的 " + old + " 改成了 " + q.kind + "，固定标识不能换题型");
                }
            }
        }
        if (!trialPassed) {
            r.add("草稿在最近一次修改后还没有试填通过，请先试填");
        }
        return r;
    }

    /** 草稿保存、试填和发布都要求选择题至少有两个选项。 */
    public static List<String> checkOptionCounts(QuestionnaireSchema schema) {
        List<String> problems = new ArrayList<>();
        for (QuestionnaireSchema.Question q : schema.questions()) {
            if (("single".equals(q.kind) || "multi".equals(q.kind)) && q.options.size() < QuestionnaireSchema.MIN_CHOICE_OPTIONS) {
                problems.add(q.where + "至少需要两个选项");
            }
        }
        return problems;
    }

    private static void checkQuestions(QuestionnaireSchema schema, List<String> r) {
        for (QuestionnaireSchema.Question q : schema.questions()) {
            if (q.score.signum() < 0) {
                r.add(q.where + "的分值不能为负");
            }
            if (q.weight.signum() <= 0) {
                r.add(q.where + "的加权系数必须大于 0");
            }
            if (q.scored()) {
                if (q.scoreSource == null || !QuestionnaireSchema.SCORE_SOURCES.contains(q.scoreSource)) {
                    r.add(q.where + "是计分题，必须设置评分来源（visitor、ai、ck）");
                } else if (q.hiddenFromVisitor && !"ck".equals(q.scoreSource)) {
                    r.add(q.where + "对访问员隐藏，评分来源必须是 ck");
                }
            }
            if ("single".equals(q.kind) || "multi".equals(q.kind)) {
                Set<String> values = new HashSet<>();
                for (QuestionnaireSchema.Option o : q.options) {
                    if (o.value() == null || o.value().isBlank()) {
                        r.add(q.where + "有选项缺少 value");
                    } else if (!values.add(o.value())) {
                        r.add(q.where + "的选项值 " + o.value() + " 重复");
                    }
                }
            }
            if ("rating".equals(q.kind) && q.maxRating <= 0) {
                r.add(q.where + "的 maxRating 必须大于 0");
            }
        }
    }

    private static void checkJumps(QuestionnaireSchema schema, List<String> r) {
        List<QuestionnaireSchema.Question> seq = schema.questions();
        // 有效跳转：源下标、目标下标
        record Jump(int from, int to) {
        }
        List<Jump> jumps = new ArrayList<>();
        // 每道单选题是否“所有选项都有有效跳转”及其跳过区间
        for (int i = 0; i < seq.size(); i++) {
            QuestionnaireSchema.Question q = seq.get(i);
            if (q.jumps.isEmpty()) {
                continue;
            }
            if (!"single".equals(q.kind)) {
                r.add(q.where + "不是单选题，不能设置跳转");
                continue;
            }
            if (q.hiddenFromVisitor) {
                r.add(q.where + "对访问员隐藏，不能设置跳转（访问员视图与服务端计分会不一致）");
            }
            for (Map.Entry<String, String> e : q.jumps.entrySet()) {
                boolean optionExists = q.options.stream().anyMatch(o -> e.getKey().equals(o.value()));
                if (!optionExists) {
                    r.add(q.where + "的跳转选项值 " + e.getKey() + " 不存在");
                    continue;
                }
                int t = schema.targetIndex(e.getValue());
                if (t < 0) {
                    r.add(q.where + "的跳转目标 " + e.getValue() + " 不存在");
                } else if (t <= i) {
                    r.add(q.where + "的跳转目标 " + e.getValue() + " 必须在本题之后");
                } else {
                    jumps.add(new Jump(i, t));
                }
            }
        }
        // 被跳过的区间里不能包含其他跳转的目标
        for (Jump a : jumps) {
            for (Jump b : jumps) {
                if (a != b && a.from() != b.from() && b.to() > a.from() && b.to() < a.to()) {
                    r.add(seq.get(a.from()).where + "的跳转会跳过题目 " + seq.get(b.to()).key + "，而它是另一个跳转的目标");
                }
            }
        }
        // 到不了的题：它之前存在必答单选题，所有选项都有有效跳转且区间都盖住它
        for (int qi = 0; qi < seq.size(); qi++) {
            for (int si = 0; si < qi; si++) {
                QuestionnaireSchema.Question s = seq.get(si);
                if (!"single".equals(s.kind) || !s.required || s.options.isEmpty()) {
                    continue;
                }
                boolean all = true;
                for (QuestionnaireSchema.Option o : s.options) {
                    String target = o.value() == null ? null : s.jumps.get(o.value());
                    int t = target == null ? -1 : schema.targetIndex(target);
                    if (t <= si || t <= qi) {
                        all = false;
                        break;
                    }
                }
                if (all) {
                    r.add(seq.get(qi).where + "到不了：必答单选题 " + s.key + " 的每个选项都会跳过它");
                    break;
                }
            }
        }
    }
}
