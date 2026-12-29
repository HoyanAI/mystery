package org.dromara.gs.questionnaire.importer;

import cn.hutool.core.util.RandomUtil;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionImportVo;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.ScriptMarkerValidator;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 导题转换器：把模板行逐行校验后生成契约格式的题目，追加到草稿末尾。纯计算，不碰数据库。
 * 有任何行级错误则整批抛出（“第 N 行：原因”换行分隔），不返回部分结果。
 *
 * @author jin
 */
public final class QuestionImportConverter {

    /** 单次导入的题目数上限 */
    public static final int MAX_QUESTIONS = 500;
    /** 每题选项数上限 */
    static final int MAX_OPTIONS = 100;
    static final int MAX_MODULE_TITLE = 200;
    static final int MAX_QUESTION_TITLE = 2000;
    static final int MAX_OPTION_LABEL = 200;
    /** 错误信息里最多列出的行数 */
    static final int MAX_ERRORS_SHOWN = 100;

    private static final BigDecimal MAX_NUMBER = BigDecimal.valueOf(10000);
    /** 评分和滑块共用设计器的默认量表上限，独立于题目分值。 */
    private static final int DEFAULT_MAX_RATING = 5;
    /** 非负、最多 2 位小数 */
    private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d{1,2})?");

    /** 题型：中文 -> {gs.kind, 组件 type} */
    private static final Map<String, String[]> KINDS = Map.ofEntries(
        Map.entry("单选", new String[] {"single", "radio"}),
        Map.entry("多选", new String[] {"multi", "checkbox"}),
        Map.entry("单行文本", new String[] {"text", "input"}),
        Map.entry("多行文本", new String[] {"textarea", "textarea"}),
        Map.entry("数值", new String[] {"number", "inputNumber"}),
        Map.entry("评分", new String[] {"rating", "rate"}),
        Map.entry("滑块", new String[] {"rating", "slider"}),
        Map.entry("日期", new String[] {"date", "datePicker"}),
        Map.entry("时间", new String[] {"time", "timePicker"}),
        Map.entry("图片", new String[] {"image", "gsAttachment"}),
        Map.entry("音频", new String[] {"audio", "gsAttachment"}),
        Map.entry("视频", new String[] {"video", "gsAttachment"}),
        Map.entry("文档", new String[] {"document", "gsAttachment"}));

    private static final Map<String, String> SOURCES = Map.of("访问员", "visitor", "ai", "ai", "ck", "ck");

    private QuestionImportConverter() {
    }

    /** 转换结果：新的完整草稿与本次导入的统计 */
    public record Result(ArrayNode schema, int questionCount, int moduleCount) {
    }

    /** 一行数据与其在 Excel 里的行号 */
    public record Row(int rowNo, GsQuestionImportVo vo) {
    }

    /**
     * @param rows  模板行（按文件顺序）
     * @param draft 当前草稿（不会被修改）
     */
    public static Result convert(List<Row> rows, JsonNode draft) {
        if (rows.isEmpty()) {
            throw new ServiceException("没有可导入的数据，请填写题目导入模板后重试");
        }
        if (rows.size() > MAX_QUESTIONS) {
            throw new ServiceException("单次最多导入 " + MAX_QUESTIONS + " 道题，请分批导入");
        }
        ArrayNode schema = draft != null && draft.isArray() ? ((ArrayNode) draft).deepCopy() : QuestionnaireJson.MAPPER.createArrayNode();
        Set<String> usedKeys = new HashSet<>();
        collectKeys(schema, usedKeys);

        List<String> errors = new ArrayList<>();
        // 先逐行校验并生成题目节点，模块分组在全部通过后做
        List<String> moduleNames = new ArrayList<>();
        List<ObjectNode> questions = new ArrayList<>();
        for (Row row : rows) {
            List<String> rowErrors = new ArrayList<>();
            ObjectNode node = buildQuestion(row.vo(), rowErrors, usedKeys);
            if (rowErrors.isEmpty() && node != null) {
                // 单题过一遍脚本标记校验，命中时定位到行
                ArrayNode probe = QuestionnaireJson.MAPPER.createArrayNode();
                probe.addObject().put("type", "gsModule").put("field", "m_probe").put("title", clean(row.vo().getModuleName()))
                    .putArray("children").add(node);
                if (!ScriptMarkerValidator.validate(probe).isEmpty()) {
                    rowErrors.add("内容包含不允许的脚本字符");
                }
            }
            for (String e : rowErrors) {
                errors.add("第 " + row.rowNo() + " 行：" + e);
            }
            moduleNames.add(clean(row.vo().getModuleName()));
            questions.add(node);
        }
        if (!errors.isEmpty()) {
            throw new ServiceException(formatErrors(errors));
        }

        int moduleCount = 0;
        ObjectNode current = null;
        String currentName = null;
        // 与草稿末尾同名的模块合并
        if (!schema.isEmpty()) {
            JsonNode last = schema.get(schema.size() - 1);
            if (last instanceof ObjectNode lastObj && "gsModule".equals(textOf(last, "type"))) {
                current = lastObj;
                currentName = textOf(last, "title");
                if (!(current.get("children") instanceof ArrayNode)) {
                    current.putArray("children");
                }
            }
        }
        boolean first = true;
        String prevName = null;
        for (int i = 0; i < questions.size(); i++) {
            String name = moduleNames.get(i);
            boolean sameAsPrev = !first && name.equals(prevName);
            boolean mergeDraftTail = first && current != null && name.equals(currentName);
            if (!sameAsPrev && !mergeDraftTail) {
                current = schema.addObject();
                current.put("type", "gsModule");
                current.put("field", newKey("m_", usedKeys));
                current.put("title", name);
                current.putArray("children");
                moduleCount++;
            }
            ((ArrayNode) current.get("children")).add(questions.get(i));
            first = false;
            prevName = name;
        }
        return new Result(schema, questions.size(), moduleCount);
    }

    private static ObjectNode buildQuestion(GsQuestionImportVo vo, List<String> errors, Set<String> usedKeys) {
        String module = clean(vo.getModuleName());
        if (module.isEmpty()) {
            errors.add("模块不能为空");
        } else if (module.length() > MAX_MODULE_TITLE) {
            errors.add("模块名称不能超过 " + MAX_MODULE_TITLE + " 个字符");
        }
        String title = clean(vo.getTitle());
        if (title.isEmpty()) {
            errors.add("题目不能为空");
        } else if (title.length() > MAX_QUESTION_TITLE) {
            errors.add("题目不能超过 " + MAX_QUESTION_TITLE + " 个字符");
        }
        String[] kind = KINDS.get(clean(vo.getKind()));
        if (kind == null) {
            errors.add(clean(vo.getKind()).isEmpty() ? "题型不能为空" : "题型不合法：" + abbreviate(clean(vo.getKind())));
        }
        boolean choice = kind != null && ("single".equals(kind[0]) || "multi".equals(kind[0]));

        List<String> labels = splitList(vo.getOptions());
        List<String> scoreTexts = splitList(vo.getOptionScores());
        List<BigDecimal> optionScores = new ArrayList<>();
        if (kind != null) {
            if (choice) {
                checkOptions(labels, scoreTexts, optionScores, errors);
            } else if (!labels.isEmpty() || !scoreTexts.isEmpty()) {
                errors.add("该题型不需要填写选项和选项分值");
            }
        }

        BigDecimal score = number(vo.getScore(), "分值", BigDecimal.ZERO, false, errors);
        BigDecimal weight = number(vo.getWeight(), "权重", BigDecimal.ONE, true, errors);
        Boolean required = yesNo(vo.getRequired(), "必答", errors);
        Boolean hiddenVisitor = yesNo(vo.getHiddenFromVisitor(), "对访问员隐藏", errors);
        Boolean hiddenClient = yesNo(vo.getHiddenFromClient(), "对客户隐藏", errors);

        String sourceText = clean(vo.getScoreSource());
        String source = null;
        if (!sourceText.isEmpty()) {
            source = SOURCES.get(sourceText.toLowerCase(Locale.ROOT));
            if (source == null) {
                errors.add("评分来源不合法：" + abbreviate(sourceText) + "，可填 访问员、AI、CK");
            }
        }
        if (Boolean.TRUE.equals(required) && score != null && score.signum() > 0) {
            if (sourceText.isEmpty()) {
                errors.add("计分题必须填写评分来源");
            } else if (source != null && Boolean.TRUE.equals(hiddenVisitor) && !"ck".equals(source)) {
                errors.add("对访问员隐藏的计分题，评分来源必须是 CK");
            }
        }
        if (!errors.isEmpty()) {
            return null;
        }

        ObjectNode q = QuestionnaireJson.MAPPER.createObjectNode();
        q.put("type", kind[1]);
        q.put("field", newKey("q_", usedKeys));
        q.put("title", title);
        if (choice) {
            ArrayNode opts = q.putArray("options");
            Set<String> optionKeys = new HashSet<>();
            for (int i = 0; i < labels.size(); i++) {
                ObjectNode o = opts.addObject();
                o.put("label", labels.get(i));
                o.put("value", newKey("o_", optionKeys));
                o.put("score", optionScores.get(i));
            }
        }
        ObjectNode gs = q.putObject("gs");
        gs.put("kind", kind[0]);
        gs.put("score", score);
        gs.put("weight", weight);
        gs.put("required", required);
        if (source != null) {
            gs.put("scoreSource", source);
        }
        gs.put("hiddenFromVisitor", hiddenVisitor);
        gs.put("hiddenFromClient", hiddenClient);
        if ("rating".equals(kind[0])) {
            gs.put("maxRating", DEFAULT_MAX_RATING);
            if ("slider".equals(kind[1])) {
                q.putObject("props").put("min", 0).put("max", DEFAULT_MAX_RATING).put("step", 1);
            }
        }
        return q;
    }

    private static void checkOptions(List<String> labels, List<String> scoreTexts, List<BigDecimal> out, List<String> errors) {
        if (labels.size() < QuestionnaireSchema.MIN_CHOICE_OPTIONS) {
            errors.add("单选和多选题至少需要两个选项");
            return;
        }
        if (labels.size() > MAX_OPTIONS) {
            errors.add("选项不能超过 " + MAX_OPTIONS + " 个");
            return;
        }
        if (labels.stream().anyMatch(String::isEmpty)) {
            errors.add("选项文字不能为空，请检查是否多了 | 分隔符");
            return;
        }
        if (new HashSet<>(labels).size() != labels.size()) {
            errors.add("选项文字不能重复");
        }
        for (String l : labels) {
            if (l.length() > MAX_OPTION_LABEL) {
                errors.add("选项文字不能超过 " + MAX_OPTION_LABEL + " 个字符");
                break;
            }
        }
        if (scoreTexts.isEmpty()) {
            // 不填选项分值视为全部 0 分
            labels.forEach(l -> out.add(BigDecimal.ZERO));
            return;
        }
        if (scoreTexts.size() != labels.size()) {
            errors.add("选项有 " + labels.size() + " 个，选项分值有 " + scoreTexts.size() + " 个，数量必须一致");
            return;
        }
        for (String s : scoreTexts) {
            BigDecimal d = parse(s);
            if (d == null) {
                errors.add("选项分值不合法：" + abbreviate(s) + "，须为 0 到 " + MAX_NUMBER.toPlainString() + " 且最多 2 位小数");
                return;
            }
            out.add(d);
        }
    }

    /** 读取非负数，最多 2 位小数，不超过上限；不合法返回 null */
    private static BigDecimal parse(String s) {
        String t = s == null ? "" : s.trim();
        if (!NUMBER.matcher(t).matches()) {
            return null;
        }
        BigDecimal d = new BigDecimal(t);
        return d.compareTo(MAX_NUMBER) > 0 ? null : d;
    }

    private static BigDecimal number(String raw, String name, BigDecimal def, boolean positive, List<String> errors) {
        String t = clean(raw);
        if (t.isEmpty()) {
            return def;
        }
        BigDecimal d = parse(t);
        if (d == null) {
            errors.add(name + "不合法：" + abbreviate(t) + "，须为 " + (positive ? "大于 0" : "0") + " 到 " + MAX_NUMBER.toPlainString() + " 且最多 2 位小数");
            return null;
        }
        if (positive && d.signum() == 0) {
            errors.add(name + "必须大于 0");
            return null;
        }
        return d;
    }

    private static Boolean yesNo(String raw, String name, List<String> errors) {
        String t = clean(raw);
        if (t.isEmpty() || "否".equals(t)) {
            return Boolean.FALSE;
        }
        if ("是".equals(t)) {
            return Boolean.TRUE;
        }
        errors.add(name + "只能填 是 或 否");
        return null;
    }

    /** 按 | 拆分并去空白；空段保留为空串，由选项校验报错 */
    private static List<String> splitList(String raw) {
        List<String> out = new ArrayList<>();
        String t = clean(raw);
        if (t.isEmpty()) {
            return out;
        }
        // 全角竖线按半角处理
        for (String s : t.replace('｜', '|').split("\\|", -1)) {
            out.add(s.trim());
        }
        return out;
    }

    private static String newKey(String prefix, Set<String> used) {
        String key;
        do {
            key = prefix + RandomUtil.randomString("abcdefghijklmnopqrstuvwxyz0123456789", 8);
        } while (!used.add(key));
        return key;
    }

    private static void collectKeys(JsonNode node, Set<String> keys) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            JsonNode f = node.get("field");
            if (f != null && f.isString()) {
                keys.add(f.stringValue());
            }
            node.forEach(c -> collectKeys(c, keys));
        } else if (node.isArray()) {
            node.forEach(c -> collectKeys(c, keys));
        }
    }

    private static String textOf(JsonNode n, String name) {
        JsonNode v = n.get(name);
        return v != null && v.isString() ? v.stringValue() : null;
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }

    private static String abbreviate(String s) {
        return s.length() > 30 ? s.substring(0, 30) + "…" : s;
    }

    private static String formatErrors(List<String> errors) {
        StringBuilder sb = new StringBuilder("导入失败，共 ").append(errors.size()).append(" 处错误，整批未写入：");
        for (int i = 0; i < Math.min(errors.size(), MAX_ERRORS_SHOWN); i++) {
            sb.append('\n').append(errors.get(i));
        }
        if (errors.size() > MAX_ERRORS_SHOWN) {
            sb.append("\n……另有 ").append(errors.size() - MAX_ERRORS_SHOWN).append(" 处错误未列出");
        }
        return sb.toString();
    }
}
