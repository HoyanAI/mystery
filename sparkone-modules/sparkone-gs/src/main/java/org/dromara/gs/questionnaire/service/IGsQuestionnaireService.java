package org.dromara.gs.questionnaire.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.questionnaire.domain.bo.GsQuestionnaireBo;
import org.dromara.gs.questionnaire.domain.bo.GsQuestionnaireCloneBo;
import org.dromara.gs.questionnaire.domain.vo.GsPublishImpactVo;
import org.dromara.gs.questionnaire.domain.vo.GsPublishResultVo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireDetailVo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireVersionVo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireVo;
import org.dromara.gs.questionnaire.domain.vo.GsTrialResultVo;
import org.dromara.gs.questionnaire.domain.vo.GsVersionDetailVo;
import tools.jackson.databind.JsonNode;

import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 问卷服务。后台方法开头都要求当前是品牌租户；renderForVisitor、questionTable 供后续批次（访问员作答、审核）调用
 *
 * @author jin
 */
public interface IGsQuestionnaireService {

    /** 分页查询（不含结构） */
    TableDataInfo<GsQuestionnaireVo> selectPage(GsQuestionnaireBo bo, PageQuery pageQuery);

    /** 详情，含草稿结构与试填状态 */
    GsQuestionnaireDetailVo selectById(Long questionnaireId);

    /** 新增，返回问卷编号。可带初始结构 */
    Long insert(GsQuestionnaireBo bo);

    /** 修改名称与计分模式；改计分模式会使试填失效 */
    void update(GsQuestionnaireBo bo);

    /** 保存草稿：校验脚本标记并解析结构，内容变化后试填失效 */
    void saveDraft(Long questionnaireId, JsonNode schema);

    /**
     * 按模板导入题目，追加到草稿末尾。任何一行有错则整批不写入
     *
     * @return 导入结果说明
     */
    String importQuestions(Long questionnaireId, InputStream input);

    /** 试填：用草稿计分，通过时记录试填哈希 */
    GsTrialResultVo trial(Long questionnaireId, Map<String, Object> answers);

    /** 检查并发布，生成版本、模块表、题目表 */
    GsPublishResultVo publish(Long questionnaireId, String versionName);

    /** 预览当前各轮次的填写情况与换版范围 */
    GsPublishImpactVo publishImpact(Long questionnaireId);

    /** 版本列表（新的在前） */
    List<GsQuestionnaireVersionVo> listVersions(Long questionnaireId);

    /** 版本详情：渲染结构与题目表 */
    GsVersionDetailVo selectVersion(Long versionId);

    /** 版本停用与恢复：0 可用，1 停用 */
    void updateVersionStatus(Long versionId, String status);

    /** 克隆草稿为新问卷，返回新问卷编号 */
    Long cloneQuestionnaire(Long questionnaireId, GsQuestionnaireCloneBo bo);

    /** 删除，只有从未发布的才能删 */
    void deleteByIds(Collection<Long> questionnaireIds);

    /** 问卷启用与停用 */
    void updateStatus(Long questionnaireId, String status);

    /**
     * 访问员渲染结构：去掉对访问员隐藏的题，去掉选项 score 与 gs.score、weight、scoreSource、hiddenFromClient。
     * <p>
     * 前置条件：调用方必须先按任务归属校验 versionId（该访问员的任务确实使用这个版本），
     * 并在对应租户上下文里调用，不得用 TenantHelper.ignore 绕过租户隔离。
     * 版本或所属问卷已停用时抛业务异常。
     */
    JsonNode renderForVisitor(Long versionId);

    /**
     * 版本的题目表（不含渲染结构）。
     * <p>
     * 前置条件：同 {@link #renderForVisitor}，调用方先校验 versionId 的归属，并在对应租户上下文里调用，不得用 TenantHelper.ignore 绕过。
     * 不检查停用状态（已作答的任务仍要按原版本审核与计分）。
     */
    GsVersionDetailVo questionTable(Long versionId);
}
