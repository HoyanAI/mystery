package org.dromara.gs.questionnaire.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.idev.excel.exception.ExcelAnalysisException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.dromara.common.excel.core.ExcelResult;
import org.dromara.common.excel.utils.ExcelUtil;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionImportVo;
import org.dromara.gs.questionnaire.importer.GsQuestionImportListener;
import java.io.IOException;
import java.io.InputStream;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.questionnaire.domain.GsProject;
import org.dromara.gs.questionnaire.domain.GsQModule;
import org.dromara.gs.questionnaire.domain.GsQQuestion;
import org.dromara.gs.questionnaire.domain.GsQuestionnaire;
import org.dromara.gs.questionnaire.domain.GsQuestionnaireVersion;
import org.dromara.gs.questionnaire.domain.bo.GsQuestionnaireBo;
import org.dromara.gs.questionnaire.domain.bo.GsQuestionnaireCloneBo;
import org.dromara.gs.questionnaire.domain.vo.GsPublishImpactVo;
import org.dromara.gs.questionnaire.domain.vo.GsPublishResultVo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireDetailVo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireVersionVo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireVo;
import org.dromara.gs.questionnaire.domain.vo.GsTrialResultVo;
import org.dromara.gs.questionnaire.domain.vo.GsVersionDetailVo;
import org.dromara.gs.questionnaire.engine.PublishChecker;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.questionnaire.engine.SchemaParseException;
import org.dromara.gs.questionnaire.engine.ScoreEngine;
import org.dromara.gs.questionnaire.engine.ScriptMarkerValidator;
import org.dromara.gs.questionnaire.engine.VisitorRenderFilter;
import org.dromara.gs.questionnaire.mapper.GsProjectMapper;
import org.dromara.gs.questionnaire.mapper.GsQModuleMapper;
import org.dromara.gs.questionnaire.mapper.GsQQuestionMapper;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireMapper;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireVersionMapper;
import org.dromara.gs.questionnaire.service.IGsQuestionnaireService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 问卷服务。五张表都是租户级表，这里不写 tenant_id 条件。
 * 草稿存在 gs_questionnaire.draft_schema；发布时在一个事务里写版本、模块表、题目表并推进 latest_version_no
 *
 * @author jin
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class GsQuestionnaireServiceImpl implements IGsQuestionnaireService {

    /** 结构文本长度上限（字符），防止异常大的请求 */
    private static final int MAX_SCHEMA_CHARS = 4_000_000;
    /** 错误信息里最多列出的脚本命中位置 */
    private static final int MAX_SCRIPT_HITS = 10;

    private final GsQuestionnaireMapper baseMapper;
    private final GsProjectMapper projectMapper;
    private final GsQuestionnaireVersionMapper versionMapper;
    private final GsQModuleMapper moduleMapper;
    private final GsQQuestionMapper questionMapper;
    private final GsPublicationRounds publicationRounds;

    @Override
    public TableDataInfo<GsQuestionnaireVo> selectPage(GsQuestionnaireBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        LambdaQueryWrapper<GsQuestionnaire> lqw = new LambdaQueryWrapper<GsQuestionnaire>()
            .select(GsQuestionnaire::getQuestionnaireId, GsQuestionnaire::getProjectId, GsQuestionnaire::getQuestionnaireName,
                GsQuestionnaire::getScoreMode, GsQuestionnaire::getLatestVersionNo, GsQuestionnaire::getStatus,
                GsQuestionnaire::getCreateTime)
            .eq(bo.getProjectId() != null, GsQuestionnaire::getProjectId, bo.getProjectId())
            .like(StrUtil.isNotBlank(bo.getQuestionnaireName()), GsQuestionnaire::getQuestionnaireName, bo.getQuestionnaireName())
            .orderByDesc(GsQuestionnaire::getQuestionnaireId);
        // 整卷开关默认开启，只有成功发布才会推进版本号。筛选必须在分页前完成。
        if (StrUtil.isNotBlank(bo.getStatus())) {
            switch (bo.getStatus()) {
                case "draft" -> lqw.eq(GsQuestionnaire::getStatus, "0").eq(GsQuestionnaire::getLatestVersionNo, 0);
                case "published" -> lqw.eq(GsQuestionnaire::getStatus, "0").gt(GsQuestionnaire::getLatestVersionNo, 0);
                case "disabled" -> lqw.eq(GsQuestionnaire::getStatus, "1");
                case "0", "1" -> lqw.eq(GsQuestionnaire::getStatus, bo.getStatus());
                default -> throw new ServiceException("状态取值不正确");
            }
        }
        Page<GsQuestionnaireVo> page = baseMapper.selectVoPage(pageQuery.build(), lqw);
        return TableDataInfo.build(page);
    }

    @Override
    public GsQuestionnaireDetailVo selectById(Long questionnaireId) {
        GsTenantGuard.requireBrandTenant();
        GsQuestionnaire q = require(questionnaireId);
        GsQuestionnaireDetailVo vo = new GsQuestionnaireDetailVo();
        vo.setQuestionnaireId(q.getQuestionnaireId());
        vo.setProjectId(q.getProjectId());
        vo.setQuestionnaireName(q.getQuestionnaireName());
        vo.setScoreMode(q.getScoreMode());
        vo.setLatestVersionNo(q.getLatestVersionNo());
        vo.setStatus(q.getStatus());
        JsonNode schema = QuestionnaireJson.read(q.getDraftSchema());
        vo.setSchema(schema == null ? QuestionnaireJson.MAPPER.createArrayNode() : schema);
        vo.setTrialPassed(isTrialPassed(q));
        return vo;
    }

    @Override
    public Long insert(GsQuestionnaireBo bo) {
        GsTenantGuard.requireBrandTenant();
        if (bo.getProjectId() == null) {
            throw new ServiceException("项目不能为空");
        }
        if (StrUtil.isBlank(bo.getQuestionnaireName())) {
            throw new ServiceException("问卷名称不能为空");
        }
        requireScoreMode(bo.getScoreMode());
        requireActiveProject(bo.getProjectId());
        JsonNode schema = bo.getSchema();
        if (schema == null || schema.isNull()) {
            schema = QuestionnaireJson.MAPPER.createArrayNode();
        } else {
            validateDraft(schema);
        }
        GsQuestionnaire q = new GsQuestionnaire();
        q.setProjectId(bo.getProjectId());
        q.setQuestionnaireName(bo.getQuestionnaireName().trim());
        q.setScoreMode(bo.getScoreMode());
        q.setDraftSchema(QuestionnaireJson.write(schema));
        q.setDraftHash(QuestionnaireJson.hash(schema));
        q.setLatestVersionNo(0);
        q.setStatus("0");
        baseMapper.insert(q);
        return q.getQuestionnaireId();
    }

    @Override
    public void update(GsQuestionnaireBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsQuestionnaire old = bo.getQuestionnaireId() == null ? null : baseMapper.selectById(bo.getQuestionnaireId());
        if (old == null) {
            throw new ServiceException("问卷不存在");
        }
        if (StrUtil.isBlank(bo.getQuestionnaireName())) {
            throw new ServiceException("问卷名称不能为空");
        }
        if (StrUtil.isNotBlank(bo.getScoreMode())) {
            requireScoreMode(bo.getScoreMode());
        }
        LambdaUpdateWrapper<GsQuestionnaire> uw = new LambdaUpdateWrapper<GsQuestionnaire>()
            .eq(GsQuestionnaire::getQuestionnaireId, old.getQuestionnaireId())
            .set(GsQuestionnaire::getQuestionnaireName, bo.getQuestionnaireName().trim());
        if (StrUtil.isNotBlank(bo.getScoreMode()) && !bo.getScoreMode().equals(old.getScoreMode())) {
            // 计分模式变了，之前的试填结果不再可信
            uw.set(GsQuestionnaire::getScoreMode, bo.getScoreMode()).set(GsQuestionnaire::getTrialHash, null);
        }
        baseMapper.update(null, uw);
    }

    @Override
    public void saveDraft(Long questionnaireId, JsonNode schema) {
        GsTenantGuard.requireBrandTenant();
        GsQuestionnaire q = require(questionnaireId);
        validateDraft(schema);
        String hash = QuestionnaireJson.hash(schema);
        // 草稿内容变了才让试填失效：试填哈希保持原值，与新哈希不等即视为未试填
        baseMapper.update(null, new LambdaUpdateWrapper<GsQuestionnaire>()
            .eq(GsQuestionnaire::getQuestionnaireId, q.getQuestionnaireId())
            .set(GsQuestionnaire::getDraftSchema, QuestionnaireJson.write(schema))
            .set(GsQuestionnaire::getDraftHash, hash));
    }

    @Override
    public String importQuestions(Long questionnaireId, InputStream input) {
        GsTenantGuard.requireBrandTenant();
        GsQuestionnaire q = require(questionnaireId);
        try (InputStream in = FileMagic.prepareToCheckMagic(input)) {
            FileMagic format = FileMagic.valueOf(in);
            if (format != FileMagic.OLE2 && format != FileMagic.OOXML) {
                throw new ServiceException("请上传有效的xls或xlsx工作簿");
            }
            GsQuestionImportListener listener = new GsQuestionImportListener(QuestionnaireJson.read(q.getDraftSchema()));
            ExcelResult<GsQuestionImportVo> result = ExcelUtil.importExcel(in, GsQuestionImportVo.class, listener);
            String message = result.getAnalysis();
            // 复用保存草稿：脚本标记与结构解析校验、更新草稿哈希（试填标记随哈希变化失效）
            saveDraft(questionnaireId, listener.getResult().schema());
            return message;
        } catch (ExcelAnalysisException e) {
            if (e.getCause() instanceof ServiceException se) {
                throw se;
            }
            throw new ServiceException("Excel文件无法解析，请检查文件是否完整并使用题目导入模板");
        } catch (IOException e) {
            throw new ServiceException("读取导入文件失败");
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("题目导入失败 questionnaireId={}", questionnaireId, e);
            throw new ServiceException("系统异常，请重试");
        }
    }

    @Override
    public GsTrialResultVo trial(Long questionnaireId, Map<String, Object> answers) {
        GsTenantGuard.requireBrandTenant();
        GsQuestionnaire q = require(questionnaireId);
        requireScoreMode(q.getScoreMode());
        QuestionnaireSchema schema = parseDraft(q);
        List<String> problems = PublishChecker.checkStructure(schema);
        if (!problems.isEmpty()) {
            throw new ServiceException("草稿结构有问题，无法试填：\n" + String.join("\n", problems));
        }
        ScoreEngine.Result r = ScoreEngine.compute(schema, answers == null ? Map.of() : answers, q.getScoreMode());
        GsTrialResultVo vo = new GsTrialResultVo();
        vo.setSkipped(r.skipped());
        vo.setSkippedModules(r.skippedModules());
        vo.setQuestionScores(r.questionScores());
        vo.setModuleScores(r.moduleScores());
        vo.setTotal(r.total());
        vo.setMissingRequired(r.missingRequired());
        vo.setPassed(r.missingRequired().isEmpty());
        if (vo.isPassed()) {
            // 带上草稿哈希条件：试填期间草稿被改了就不记录
            baseMapper.update(null, new LambdaUpdateWrapper<GsQuestionnaire>()
                .eq(GsQuestionnaire::getQuestionnaireId, q.getQuestionnaireId())
                .eq(GsQuestionnaire::getDraftHash, q.getDraftHash())
                .set(GsQuestionnaire::getTrialHash, q.getDraftHash()));
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GsPublishResultVo publish(Long questionnaireId, String versionName) {
        GsTenantGuard.requireBrandTenant();
        GsQuestionnaire q = require(questionnaireId);
        if ("1".equals(q.getStatus())) {
            throw new ServiceException("问卷已停用，不能发布");
        }
        requireScoreMode(q.getScoreMode());
        QuestionnaireSchema schema = parseDraft(q);
        List<String> problems = PublishChecker.check(schema, publishedKinds(questionnaireId), isTrialPassed(q));
        if (!problems.isEmpty()) {
            throw new ServiceException("发布检查未通过：\n" + String.join("\n", problems));
        }
        String name = versionName == null || versionName.isBlank() ? null : versionName.strip();
        if (name != null && name.length() > 64) {
            throw new ServiceException("版本名称不能超过64个字符");
        }
        int versionNo = q.getLatestVersionNo() + 1;
        // 带条件更新当作乐观锁：并发发布时只有一个能把 latest_version_no 推进，同时要求草稿没有在检查后被改
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsQuestionnaire>()
            .eq(GsQuestionnaire::getQuestionnaireId, questionnaireId)
            .eq(GsQuestionnaire::getLatestVersionNo, q.getLatestVersionNo())
            .eq(GsQuestionnaire::getDraftHash, q.getDraftHash())
            .eq(GsQuestionnaire::getScoreMode, q.getScoreMode())
            .eq(GsQuestionnaire::getTrialHash, q.getTrialHash())
            .set(GsQuestionnaire::getLatestVersionNo, versionNo));
        if (rows == 0) {
            throw new ServiceException("问卷刚被其他人修改或发布，请刷新后重试");
        }
        GsQuestionnaireVersion v = new GsQuestionnaireVersion();
        v.setVersionId(IdWorker.getId());
        v.setQuestionnaireId(questionnaireId);
        v.setVersionNo(versionNo);
        v.setVersionName(name);
        v.setScoreMode(q.getScoreMode());
        v.setRenderSchema(q.getDraftSchema());
        v.setStatus("0");
        v.setPublishedBy(LoginHelper.getUserId());
        v.setPublishedTime(new Date());
        versionMapper.insert(v);
        compile(v.getVersionId(), schema);
        GsPublishImpactVo impact = publicationRounds.apply(questionnaireId, v.getVersionId());
        return new GsPublishResultVo(v.getVersionId(), versionNo, name, impact.rounds());
    }

    @Override
    public GsPublishImpactVo publishImpact(Long questionnaireId) {
        GsTenantGuard.requireBrandTenant();
        require(questionnaireId);
        return publicationRounds.preview(questionnaireId);
    }

    /** 把结构编译成模块表、题目表 */
    private void compile(Long versionId, QuestionnaireSchema schema) {
        List<GsQModule> modules = new ArrayList<>();
        List<GsQQuestion> questions = new ArrayList<>();
        int moduleSort = 0;
        int questionSort = 0;
        for (QuestionnaireSchema.Module m : schema.modules()) {
            GsQModule gm = new GsQModule();
            gm.setModuleId(IdWorker.getId());
            gm.setVersionId(versionId);
            gm.setModuleKey(m.key);
            gm.setTitle(m.title);
            gm.setSort(++moduleSort);
            modules.add(gm);
            for (QuestionnaireSchema.Question q : m.questions) {
                GsQQuestion gq = new GsQQuestion();
                gq.setQuestionId(IdWorker.getId());
                gq.setVersionId(versionId);
                gq.setModuleId(gm.getModuleId());
                gq.setQuestionKey(q.key);
                gq.setKind(q.kind);
                gq.setTitle(q.title);
                gq.setSort(++questionSort);
                gq.setScore(q.score);
                gq.setWeight(q.weight);
                gq.setRequired(q.required);
                gq.setScoreSource(q.scoreSource);
                gq.setHiddenFromVisitor(q.hiddenFromVisitor);
                gq.setHiddenFromClient(q.hiddenFromClient);
                gq.setTranscribe(q.transcribe);
                gq.setOptions(QuestionnaireJson.write(q.options));
                gq.setJumps(QuestionnaireJson.write(q.jumps));
                Map<String, Object> extra = new LinkedHashMap<>(q.extra);
                if ("rating".equals(q.kind)) {
                    extra.put("maxRating", q.maxRating);
                }
                gq.setExtra(QuestionnaireJson.write(extra));
                questions.add(gq);
            }
        }
        moduleMapper.insertBatch(modules);
        if (!questions.isEmpty()) {
            questionMapper.insertBatch(questions);
        }
    }

    @Override
    public List<GsQuestionnaireVersionVo> listVersions(Long questionnaireId) {
        GsTenantGuard.requireBrandTenant();
        require(questionnaireId);
        return versionMapper.selectVoList(new LambdaQueryWrapper<GsQuestionnaireVersion>()
            .select(GsQuestionnaireVersion::getVersionId, GsQuestionnaireVersion::getQuestionnaireId,
                GsQuestionnaireVersion::getVersionNo, GsQuestionnaireVersion::getVersionName, GsQuestionnaireVersion::getScoreMode,
                GsQuestionnaireVersion::getStatus, GsQuestionnaireVersion::getPublishedTime)
            .eq(GsQuestionnaireVersion::getQuestionnaireId, questionnaireId)
            .orderByDesc(GsQuestionnaireVersion::getVersionNo));
    }

    @Override
    public GsVersionDetailVo selectVersion(Long versionId) {
        GsTenantGuard.requireBrandTenant();
        GsVersionDetailVo vo = questionTable(versionId);
        vo.setRenderSchema(QuestionnaireJson.read(requireVersion(versionId).getRenderSchema()));
        return vo;
    }

    @Override
    public void updateVersionStatus(Long versionId, String status) {
        GsTenantGuard.requireBrandTenant();
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new ServiceException("状态取值不正确");
        }
        requireVersion(versionId);
        // 只改状态，不动已发布的内容
        versionMapper.update(null, new LambdaUpdateWrapper<GsQuestionnaireVersion>()
            .eq(GsQuestionnaireVersion::getVersionId, versionId).set(GsQuestionnaireVersion::getStatus, status));
    }

    @Override
    public Long cloneQuestionnaire(Long questionnaireId, GsQuestionnaireCloneBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsQuestionnaire src = require(questionnaireId);
        requireActiveProject(bo.getProjectId());
        GsQuestionnaire q = new GsQuestionnaire();
        q.setProjectId(bo.getProjectId());
        q.setQuestionnaireName(bo.getQuestionnaireName().trim());
        q.setScoreMode(src.getScoreMode());
        q.setDraftSchema(src.getDraftSchema());
        q.setDraftHash(src.getDraftHash());
        q.setLatestVersionNo(0);
        q.setStatus("0");
        baseMapper.insert(q);
        return q.getQuestionnaireId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByIds(Collection<Long> questionnaireIds) {
        GsTenantGuard.requireBrandTenant();
        if (CollUtil.isEmpty(questionnaireIds)) {
            throw new ServiceException("请选择要删除的问卷");
        }
        Set<Long> ids = new HashSet<>(questionnaireIds);
        List<GsQuestionnaire> list = baseMapper.selectByIds(ids);
        if (list.size() != ids.size()) {
            throw new ServiceException("问卷不存在");
        }
        for (GsQuestionnaire q : list) {
            if (q.getLatestVersionNo() != null && q.getLatestVersionNo() > 0) {
                throw new ServiceException("问卷「" + q.getQuestionnaireName() + "」已发布过，不能删除，请改为停用");
            }
        }
        // 带“从未发布”条件删除：检查之后若有人发布，影响行数对不上，整体回滚
        int rows = baseMapper.delete(new LambdaQueryWrapper<GsQuestionnaire>()
            .in(GsQuestionnaire::getQuestionnaireId, ids).eq(GsQuestionnaire::getLatestVersionNo, 0));
        if (rows != ids.size()) {
            throw new ServiceException("问卷刚被发布或已被删除，请刷新后重试");
        }
    }

    @Override
    public void updateStatus(Long questionnaireId, String status) {
        GsTenantGuard.requireBrandTenant();
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new ServiceException("状态取值不正确");
        }
        require(questionnaireId);
        baseMapper.update(null, new LambdaUpdateWrapper<GsQuestionnaire>()
            .eq(GsQuestionnaire::getQuestionnaireId, questionnaireId).set(GsQuestionnaire::getStatus, status));
    }

    @Override
    public JsonNode renderForVisitor(Long versionId) {
        GsQuestionnaireVersion v = requireVersion(versionId);
        GsQuestionnaire q = baseMapper.selectById(v.getQuestionnaireId());
        if (q == null) {
            throw new ServiceException("问卷不存在");
        }
        if ("1".equals(v.getStatus()) || "1".equals(q.getStatus())) {
            throw new ServiceException("问卷版本已停用");
        }
        JsonNode render = QuestionnaireJson.read(v.getRenderSchema());
        return VisitorRenderFilter.filter(render);
    }

    @Override
    public GsVersionDetailVo questionTable(Long versionId) {
        GsQuestionnaireVersion v = requireVersion(versionId);
        GsVersionDetailVo vo = new GsVersionDetailVo();
        vo.setVersionId(v.getVersionId());
        vo.setQuestionnaireId(v.getQuestionnaireId());
        vo.setVersionNo(v.getVersionNo());
        vo.setVersionName(v.getVersionName());
        vo.setScoreMode(v.getScoreMode());
        vo.setStatus(v.getStatus());
        List<GsQModule> modules = moduleMapper.selectList(new LambdaQueryWrapper<GsQModule>()
            .eq(GsQModule::getVersionId, versionId).orderByAsc(GsQModule::getSort));
        Map<Long, String> moduleKeys = modules.stream().collect(Collectors.toMap(GsQModule::getModuleId, GsQModule::getModuleKey));
        List<GsVersionDetailVo.ModuleRow> mrows = new ArrayList<>();
        for (GsQModule m : modules) {
            GsVersionDetailVo.ModuleRow r = new GsVersionDetailVo.ModuleRow();
            r.setModuleKey(m.getModuleKey());
            r.setTitle(m.getTitle());
            r.setSort(m.getSort());
            mrows.add(r);
        }
        List<GsVersionDetailVo.QuestionRow> qrows = new ArrayList<>();
        for (GsQQuestion q : questionMapper.selectList(new LambdaQueryWrapper<GsQQuestion>()
            .eq(GsQQuestion::getVersionId, versionId).orderByAsc(GsQQuestion::getSort))) {
            GsVersionDetailVo.QuestionRow r = new GsVersionDetailVo.QuestionRow();
            r.setQuestionKey(q.getQuestionKey());
            r.setModuleKey(moduleKeys.get(q.getModuleId()));
            r.setKind(q.getKind());
            r.setTitle(q.getTitle());
            r.setSort(q.getSort());
            r.setScore(q.getScore());
            r.setWeight(q.getWeight());
            r.setRequired(q.getRequired());
            r.setScoreSource(q.getScoreSource());
            r.setHiddenFromVisitor(q.getHiddenFromVisitor());
            r.setHiddenFromClient(q.getHiddenFromClient());
            r.setTranscribe(q.getTranscribe());
            r.setOptions(QuestionnaireJson.read(q.getOptions()));
            r.setJumps(QuestionnaireJson.read(q.getJumps()));
            r.setExtra(QuestionnaireJson.read(q.getExtra()));
            qrows.add(r);
        }
        vo.setModules(mrows);
        vo.setQuestions(qrows);
        return vo;
    }

    // ---------- 内部方法 ----------

    private GsQuestionnaire require(Long id) {
        GsQuestionnaire q = id == null ? null : baseMapper.selectById(id);
        if (q == null) {
            throw new ServiceException("问卷不存在");
        }
        return q;
    }

    private GsQuestionnaireVersion requireVersion(Long id) {
        GsQuestionnaireVersion v = id == null ? null : versionMapper.selectById(id);
        if (v == null) {
            throw new ServiceException("问卷版本不存在");
        }
        return v;
    }

    private void requireActiveProject(Long projectId) {
        GsProject p = projectMapper.selectById(projectId);
        if (p == null) {
            throw new ServiceException("项目不存在");
        }
        if ("1".equals(p.getStatus())) {
            throw new ServiceException("项目已归档，不能在其下新增问卷");
        }
    }

    private static void requireScoreMode(String mode) {
        if (!ScoreEngine.isValidMode(mode)) {
            throw new ServiceException("计分模式只能是 pass_rate 或 weighted");
        }
    }

    private static boolean isTrialPassed(GsQuestionnaire q) {
        return q.getTrialHash() != null && q.getTrialHash().equals(q.getDraftHash());
    }

    /** 保存草稿前的校验：必须是数组、不含脚本标记、能解析、选择题至少两项 */
    private static void validateDraft(JsonNode schema) {
        if (schema == null || !schema.isArray()) {
            throw new ServiceException("问卷结构必须是规则数组");
        }
        if (QuestionnaireJson.write(schema).length() > MAX_SCHEMA_CHARS) {
            throw new ServiceException("问卷结构过大");
        }
        List<String> hits = ScriptMarkerValidator.validate(schema);
        if (!hits.isEmpty()) {
            String shown = String.join("、", hits.subList(0, Math.min(MAX_SCRIPT_HITS, hits.size())));
            throw new ServiceException("问卷结构包含不允许的脚本内容，共 " + hits.size() + " 处，位置：" + shown);
        }
        try {
            List<String> problems = PublishChecker.checkOptionCounts(QuestionnaireSchemaParser.parse(schema));
            if (!problems.isEmpty()) {
                throw new ServiceException("问卷结构不合法：\n" + String.join("\n", problems));
            }
        } catch (SchemaParseException e) {
            throw new ServiceException("问卷结构不合法：" + e.getMessage());
        }
    }

    private static QuestionnaireSchema parseDraft(GsQuestionnaire q) {
        try {
            return QuestionnaireSchemaParser.parse(q.getDraftSchema());
        } catch (SchemaParseException e) {
            throw new ServiceException("问卷结构不合法：" + e.getMessage());
        }
    }

    /** 该问卷所有版本里出现过的题目标识与题型 */
    private Map<String, String> publishedKinds(Long questionnaireId) {
        List<Long> versionIds = versionMapper.selectList(new LambdaQueryWrapper<GsQuestionnaireVersion>()
            .select(GsQuestionnaireVersion::getVersionId)
            .eq(GsQuestionnaireVersion::getQuestionnaireId, questionnaireId))
            .stream().map(GsQuestionnaireVersion::getVersionId).toList();
        Map<String, String> kinds = new HashMap<>();
        if (versionIds.isEmpty()) {
            return kinds;
        }
        for (GsQQuestion q : questionMapper.selectList(new LambdaQueryWrapper<GsQQuestion>()
            .select(GsQQuestion::getQuestionKey, GsQQuestion::getKind)
            .in(GsQQuestion::getVersionId, versionIds))) {
            kinds.putIfAbsent(q.getQuestionKey(), q.getKind());
        }
        return kinds;
    }
}
