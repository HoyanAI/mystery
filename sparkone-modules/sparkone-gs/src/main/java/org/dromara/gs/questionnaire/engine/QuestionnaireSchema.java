package org.dromara.gs.questionnaire.engine;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 解析后的问卷结构：模块、题目、选项、跳转。纯 Java，不依赖 Spring 与数据库。
 * 解析时发现的“规则类问题”（前缀、重复、kind 不合法等）不抛异常，收集在 problems 里，由发布检查统一返回。
 *
 * @author jin
 */
public final class QuestionnaireSchema {

    /** 12 种题型 */
    public static final Set<String> KINDS = Set.of("single", "multi", "text", "textarea", "number", "rating",
        "date", "time", "image", "audio", "video", "document");

    /** 跳转目标哨兵：跳到问卷末尾（源题之后的题全部跳过） */
    public static final String END = "$end";

    /** 评分来源 */
    public static final Set<String> SCORE_SOURCES = Set.of("visitor", "ai", "ck");

    /** 单选和多选题的最少选项数 */
    public static final int MIN_CHOICE_OPTIONS = 2;

    /** 选项 */
    public record Option(String label, String value, BigDecimal score) {
    }

    /** 题目 */
    public static final class Question {
        public String key;
        public String moduleKey;
        public String kind;
        public String title;
        public List<Option> options = new ArrayList<>();
        public BigDecimal score = BigDecimal.ZERO;
        public BigDecimal weight = BigDecimal.ONE;
        public boolean required;
        public String scoreSource;
        public boolean hiddenFromVisitor;
        public boolean hiddenFromClient;
        public boolean transcribe;
        /** 选项值 -> 目标题 field，保持声明顺序 */
        public Map<String, String> jumps = new LinkedHashMap<>();
        public int maxRating = 5;
        /** 附件格式、数值的 min、max、precision 等 */
        public Map<String, Object> extra = new LinkedHashMap<>();
        /** 位置描述，用于错误信息，例如“第 2 个模块「迎宾」第 3 题” */
        public String where;

        /** 选答题保留分值配置和答案，不参与计分或判定。显隐与跳题由各业务环节另行处理。 */
        public boolean scored() {
            return required && score.signum() > 0;
        }

        public BigDecimal effectiveScore() {
            return scored() ? score : BigDecimal.ZERO;
        }
    }

    /** 模块 */
    public static final class Module {
        public String key;
        public String title;
        public List<Question> questions = new ArrayList<>();
        public String where;
    }

    private final List<Module> modules;
    private final List<String> problems;
    private final List<Question> sequence = new ArrayList<>();
    private final Map<String, Integer> indexByKey = new LinkedHashMap<>();

    QuestionnaireSchema(List<Module> modules, List<String> problems) {
        this.modules = modules;
        this.problems = problems;
        for (Module m : modules) {
            sequence.addAll(m.questions);
        }
        for (int i = 0; i < sequence.size(); i++) {
            indexByKey.putIfAbsent(sequence.get(i).key, i);
        }
    }

    /** 模块列表（按顺序） */
    public List<Module> modules() {
        return modules;
    }

    /** 全局题目序列：按模块顺序、模块内顺序拼接 */
    public List<Question> questions() {
        return sequence;
    }

    /** 题目在全局序列中的下标，不存在返回 -1 */
    public int indexOf(String questionKey) {
        Integer i = indexByKey.get(questionKey);
        return i == null ? -1 : i;
    }

    /** 跳转目标在全局序列中的下标：{@link #END} 为序列长度，不存在返回 -1 */
    public int targetIndex(String target) {
        return END.equals(target) ? sequence.size() : indexOf(target);
    }

    /** 解析阶段发现的结构问题（中文，带位置） */
    public List<String> problems() {
        return problems;
    }
}
