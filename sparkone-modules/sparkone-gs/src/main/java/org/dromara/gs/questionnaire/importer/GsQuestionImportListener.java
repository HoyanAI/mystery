package org.dromara.gs.questionnaire.importer;

import cn.idev.excel.context.AnalysisContext;
import cn.idev.excel.event.AnalysisEventListener;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.excel.core.ExcelListener;
import org.dromara.common.excel.core.ExcelResult;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionImportVo;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/**
 * 题目导入监听器：先缓存全部行（超过上限立即拒绝），读完后统一转换。不写库，结果由调用方取走再保存草稿。
 *
 * @author jin
 */
@Slf4j
public class GsQuestionImportListener extends AnalysisEventListener<GsQuestionImportVo> implements ExcelListener<GsQuestionImportVo> {

    private final JsonNode draft;
    private final List<QuestionImportConverter.Row> rows = new ArrayList<>();
    private QuestionImportConverter.Result result;

    public GsQuestionImportListener(JsonNode draft) {
        this.draft = draft;
    }

    @Override
    public void invoke(GsQuestionImportVo vo, AnalysisContext context) {
        if (rows.size() >= QuestionImportConverter.MAX_QUESTIONS) {
            throw new ServiceException("单次最多导入 " + QuestionImportConverter.MAX_QUESTIONS + " 道题，请分批导入");
        }
        rows.add(new QuestionImportConverter.Row(rowNo(context), vo));
    }

    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {
        try {
            result = QuestionImportConverter.convert(rows, draft);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            // 细节只写日志，不返回给用户
            log.error("题目导入转换失败", e);
            throw new ServiceException("系统异常，请重试");
        }
    }

    /** 转换结果，读取完成且无错误时才有值 */
    public QuestionImportConverter.Result getResult() {
        return result;
    }

    private static int rowNo(AnalysisContext context) {
        if (context == null || context.readRowHolder() == null) {
            return 0;
        }
        return context.readRowHolder().getRowIndex() + 1;
    }

    @Override
    public ExcelResult<GsQuestionImportVo> getExcelResult() {
        return new ExcelResult<>() {
            @Override
            public String getAnalysis() {
                return result == null ? "" : "成功导入 " + result.questionCount() + " 道题，涉及 " + result.moduleCount() + " 个新模块";
            }

            @Override
            public List<GsQuestionImportVo> getList() {
                return null;
            }

            @Override
            public List<String> getErrorList() {
                return null;
            }
        };
    }
}
