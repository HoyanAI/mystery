package org.dromara.gs.exam.importer;

import cn.hutool.core.util.IdUtil;
import cn.idev.excel.FastExcel;
import cn.idev.excel.context.AnalysisContext;
import cn.idev.excel.event.AnalysisEventListener;
import cn.idev.excel.exception.ExcelAnalysisException;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.exam.engine.ExamQuestion;
import org.dromara.gs.exam.engine.ExamQuestions;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 考试导题：读 Excel、逐行校验并生成题目，不写库。有任何错误就整批拒绝，并列出每一行的原因
 *
 * @author jin
 */
public final class ExamQuestionImporter {

    static final int MAX_ROWS = 200;
    private static final int MAX_ERRORS_SHOWN = 100;
    private static final Map<String, String> KINDS = Map.of("单选", ExamQuestions.SINGLE, "多选", ExamQuestions.MULTI,
        "判断", ExamQuestions.JUDGE);
    private static final Map<String, String> JUDGE_ANSWERS = Map.of("正确", ExamQuestions.JUDGE_TRUE,
        "对", ExamQuestions.JUDGE_TRUE, "错误", ExamQuestions.JUDGE_FALSE, "错", ExamQuestions.JUDGE_FALSE);

    record Row(int rowNo, GsExamQuestionImportVo vo) {
    }

    private ExamQuestionImporter() {
    }

    public static List<ExamQuestion> read(InputStream input) {
        List<Row> rows = new ArrayList<>();
        try (InputStream in = FileMagic.prepareToCheckMagic(input)) {
            FileMagic format = FileMagic.valueOf(in);
            if (format != FileMagic.OLE2 && format != FileMagic.OOXML) {
                throw new ServiceException("请上传有效的xls或xlsx工作簿");
            }
            FastExcel.read(in, GsExamQuestionImportVo.class, new AnalysisEventListener<GsExamQuestionImportVo>() {
                @Override
                public void invoke(GsExamQuestionImportVo vo, AnalysisContext context) {
                    if (rows.size() >= MAX_ROWS) {
                        throw new ServiceException("单次最多导入 " + MAX_ROWS + " 道题，请分批导入");
                    }
                    rows.add(new Row(context.readRowHolder().getRowIndex() + 1, vo));
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                    // 读完后统一转换
                }
            }).sheet().doRead();
        } catch (ExcelAnalysisException e) {
            if (e.getCause() instanceof ServiceException se) {
                throw se;
            }
            throw new ServiceException("Excel文件无法解析，请检查文件是否完整并使用考试导题模板");
        } catch (IOException e) {
            throw new ServiceException("读取导入文件失败");
        }
        return convert(rows);
    }

    static List<ExamQuestion> convert(List<Row> rows) {
        if (rows.isEmpty()) {
            throw new ServiceException("没有可导入的数据，请填写考试导题模板后重试");
        }
        List<String> errors = new ArrayList<>();
        List<ExamQuestion> questions = new ArrayList<>();
        for (Row row : rows) {
            try {
                ExamQuestion q = ExamQuestions.normalizeDraft(List.of(question(row.vo()))).get(0);
                List<String> problems = ExamQuestions.checkPublish(List.of(q));
                problems.forEach(p -> errors.add("第 " + row.rowNo() + " 行：" + p.replace("第 1 题：", "")));
                questions.add(q);
            } catch (ServiceException e) {
                errors.add("第 " + row.rowNo() + " 行：" + e.getMessage().replace("第 1 题的", ""));
            }
        }
        if (!errors.isEmpty()) {
            String more = errors.size() > MAX_ERRORS_SHOWN ? "\n……另有 " + (errors.size() - MAX_ERRORS_SHOWN) + " 处错误未列出" : "";
            throw new ServiceException("导入失败，共 " + errors.size() + " 处错误，整批未导入：\n"
                + String.join("\n", errors.subList(0, Math.min(errors.size(), MAX_ERRORS_SHOWN))) + more);
        }
        return questions;
    }

    private static ExamQuestion question(GsExamQuestionImportVo vo) {
        String kind = KINDS.get(clean(vo.getKind()));
        if (kind == null) {
            throw new ServiceException("题型只能填 单选、多选 或 判断");
        }
        List<ExamQuestion.Option> options = new ArrayList<>();
        List<String> answer;
        String answerText = clean(vo.getAnswer());
        if (ExamQuestions.JUDGE.equals(kind)) {
            String value = JUDGE_ANSWERS.get(answerText);
            if (value == null) {
                throw new ServiceException("判断题的正确答案只能填 正确 或 错误");
            }
            answer = List.of(value);
        } else {
            String text = clean(vo.getOptions()).replace('｜', '|');
            if (!text.isEmpty()) {
                for (String label : text.split("\\|", -1)) {
                    options.add(new ExamQuestion.Option("o" + (options.size() + 1), label.trim()));
                }
            }
            answer = letters(answerText, options.size());
        }
        return new ExamQuestion("q" + IdUtil.fastSimpleUUID().substring(0, 16), kind, vo.getTitle(), options, answer,
            score(vo.getScore()), vo.getAnalysis());
    }

    /** 字母转成选项值，允许写成 A,C 或 A、C */
    private static List<String> letters(String text, int optionCount) {
        TreeSet<Integer> indexes = new TreeSet<>();
        for (char c : text.toUpperCase().replaceAll("[\\s,，、|]", "").toCharArray()) {
            int i = c - 'A';
            if (i < 0 || i >= optionCount) {
                throw new ServiceException("正确答案“" + (text.length() > 30 ? text.substring(0, 30) + "…" : text)
                    + "”不对，请填选项序号字母，如 A 或 ACD");
            }
            indexes.add(i);
        }
        return indexes.stream().map(i -> "o" + (i + 1)).toList();
    }

    private static Integer score(String raw) {
        String t = clean(raw);
        if (t.isEmpty()) {
            return 1;
        }
        if (!t.matches("\\d{1,3}")) {
            throw new ServiceException("分值必须是整数");
        }
        return Integer.valueOf(t);
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }
}
