package org.dromara.gs.exam.engine;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import tools.jackson.core.type.TypeReference;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 考题的读写与校验（不依赖 Spring）。
 * 保存草稿只拦结构错误，允许题目没写完；发布前再做完整检查
 *
 * @author jin
 */
public final class ExamQuestions {

    public static final String SINGLE = "single";
    public static final String MULTI = "multi";
    public static final String JUDGE = "judge";
    public static final String JUDGE_TRUE = "true";
    public static final String JUDGE_FALSE = "false";

    static final int MAX_QUESTIONS = 200;
    static final int MAX_OPTIONS = 20;
    static final int MAX_TITLE = 1000;
    static final int MAX_LABEL = 500;
    static final int MAX_ANALYSIS = 2000;
    static final int MAX_SCORE = 100;

    private static final Set<String> KINDS = Set.of(SINGLE, MULTI, JUDGE);
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_]{1,32}");
    private static final List<ExamQuestion.Option> JUDGE_OPTIONS = List.of(
        new ExamQuestion.Option(JUDGE_TRUE, "正确"), new ExamQuestion.Option(JUDGE_FALSE, "错误"));
    private static final TypeReference<List<ExamQuestion>> TYPE = new TypeReference<>() {
    };

    private ExamQuestions() {
    }

    /** 读库里的题目 JSON */
    public static List<ExamQuestion> read(String json) {
        return json == null || json.isBlank() ? List.of() : QuestionnaireJson.MAPPER.readValue(json, TYPE);
    }

    /**
     * 保存草稿时的规范化：去首尾空白、补空集合、判断题固定选项。题目标识、题型或长度不合法时报错
     */
    public static List<ExamQuestion> normalizeDraft(List<ExamQuestion> source) {
        if (source == null) {
            return List.of();
        }
        if (source.size() > MAX_QUESTIONS) {
            throw new ServiceException("一份试卷最多 " + MAX_QUESTIONS + " 题");
        }
        List<ExamQuestion> result = new ArrayList<>(source.size());
        Set<String> keys = new HashSet<>();
        for (int i = 0; i < source.size(); i++) {
            ExamQuestion q = source.get(i);
            String at = "第 " + (i + 1) + " 题";
            if (q == null || q.key() == null || !KEY.matcher(q.key()).matches()) {
                throw new ServiceException(at + "的题目标识不合法");
            }
            if (!keys.add(q.key())) {
                throw new ServiceException(at + "的题目标识重复");
            }
            if (q.kind() == null || !KINDS.contains(q.kind())) {
                throw new ServiceException(at + "的题型只能是单选、多选或判断");
            }
            result.add(new ExamQuestion(q.key(), q.kind(), text(q.title(), MAX_TITLE, at + "的题干"),
                JUDGE.equals(q.kind()) ? JUDGE_OPTIONS : options(q.options(), at),
                q.answer() == null ? List.of() : q.answer().stream().filter(a -> a != null).distinct().toList(),
                q.score() == null ? 1 : q.score(), text(q.analysis(), MAX_ANALYSIS, at + "的解析")));
        }
        return List.copyOf(result);
    }

    private static List<ExamQuestion.Option> options(List<ExamQuestion.Option> source, String at) {
        if (source == null) {
            return List.of();
        }
        if (source.size() > MAX_OPTIONS) {
            throw new ServiceException(at + "最多 " + MAX_OPTIONS + " 个选项");
        }
        List<ExamQuestion.Option> result = new ArrayList<>(source.size());
        Set<String> values = new HashSet<>();
        for (ExamQuestion.Option o : source) {
            if (o == null || o.value() == null || !KEY.matcher(o.value()).matches() || !values.add(o.value())) {
                throw new ServiceException(at + "的选项标识不合法或重复");
            }
            result.add(new ExamQuestion.Option(o.value(), text(o.label(), MAX_LABEL, at + "的选项")));
        }
        return List.copyOf(result);
    }

    private static String text(String s, int max, String name) {
        // PostgreSQL 的 jsonb 不接受空字符 U+0000
        String t = s == null ? "" : s.replace("\u0000", "").strip();
        if (t.length() > max) {
            throw new ServiceException(name + "不能超过 " + max + " 个字");
        }
        return t;
    }

    /** 某次考试的题目顺序。以考试记录编号为种子，同一次考试刷新后顺序不变，不需要另外保存 */
    public static List<ExamQuestion> ordered(List<ExamQuestion> questions, boolean shuffle, long attemptId) {
        if (!shuffle) {
            return questions;
        }
        List<ExamQuestion> result = new ArrayList<>(questions);
        Collections.shuffle(result, new Random(attemptId));
        return List.copyOf(result);
    }

    /** 检查交卷内容：题目和选项必须属于本卷 */
    public static Map<String, List<String>> checkAnswers(List<ExamQuestion> questions, Map<String, List<String>> source) {
        Map<String, ExamQuestion> byKey = new HashMap<>();
        questions.forEach(q -> byKey.put(q.key(), q));
        Map<String, List<String>> result = new LinkedHashMap<>();
        source.forEach((key, chosen) -> {
            ExamQuestion q = byKey.get(key);
            if (q == null) {
                throw new ServiceException("作答内容与试卷不符，请返回后重新进入考试");
            }
            List<String> values = chosen == null ? List.of() : chosen.stream().distinct().toList();
            Set<String> valid = new HashSet<>();
            q.options().forEach(o -> valid.add(o.value()));
            if (!valid.containsAll(values) || (!MULTI.equals(q.kind()) && values.size() > 1)) {
                throw new ServiceException("作答内容与试卷不符，请返回后重新进入考试");
            }
            if (!values.isEmpty()) {
                result.put(key, values);
            }
        });
        return result;
    }

    /** 发布前的完整检查，返回全部问题；空列表表示可以发布 */
    public static List<String> checkPublish(List<ExamQuestion> questions) {
        List<String> problems = new ArrayList<>();
        if (questions.isEmpty()) {
            problems.add("试卷至少要有一道题");
        }
        for (int i = 0; i < questions.size(); i++) {
            ExamQuestion q = questions.get(i);
            String at = "第 " + (i + 1) + " 题：";
            if (q.title().isEmpty()) {
                problems.add(at + "题干不能为空");
            }
            if (q.score() < 1 || q.score() > MAX_SCORE) {
                problems.add(at + "分值必须在 1 到 " + MAX_SCORE + " 之间");
            }
            if (q.options().size() < 2) {
                problems.add(at + "至少要有两个选项");
            }
            Set<String> labels = new HashSet<>();
            Set<String> values = new HashSet<>();
            for (ExamQuestion.Option o : q.options()) {
                values.add(o.value());
                if (o.label().isEmpty()) {
                    problems.add(at + "选项内容不能为空");
                } else if (!labels.add(o.label())) {
                    problems.add(at + "选项“" + o.label() + "”重复");
                }
            }
            if (q.answer().isEmpty()) {
                problems.add(at + "没有设置正确答案");
            } else if (!values.containsAll(q.answer())) {
                problems.add(at + "正确答案不在选项里");
            } else if (!MULTI.equals(q.kind()) && q.answer().size() != 1) {
                problems.add(at + "只能有一个正确答案");
            }
        }
        return problems;
    }
}
