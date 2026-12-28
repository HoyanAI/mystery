package org.dromara.gs.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.GsExamPaper;
import org.dromara.gs.exam.domain.GsExamPaperVersion;
import org.dromara.gs.exam.domain.bo.GsExamDraftBo;
import org.dromara.gs.exam.domain.bo.GsExamPaperBo;
import org.dromara.gs.exam.domain.vo.GsExamMaterialVo;
import org.dromara.gs.exam.domain.vo.GsExamPaperVo;
import org.dromara.gs.exam.domain.vo.GsExamVersionVo;
import org.dromara.gs.exam.engine.ExamQuestion;
import org.dromara.gs.exam.engine.ExamQuestions;
import org.dromara.gs.exam.mapper.GsExamPaperMapper;
import org.dromara.gs.exam.mapper.GsExamPaperVersionMapper;
import org.dromara.gs.questionnaire.domain.GsProject;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.mapper.GsProjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 试卷的草稿、发布与停用（后台）。通识与项目共用，权限和租户边界由 {@link GsExamSpace} 处理
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsExamPaperService {

    private static final String NOT_FOUND = "试卷不存在";

    /** 参与哈希的草稿内容；免考开关不进版本，改它不算未发布的修改 */
    private record DraftContent(List<ExamQuestion> questions, List<Long> materials, Integer passRate, Integer maxAttempts,
                                boolean shuffle) {
    }

    private final GsExamPaperMapper paperMapper;
    private final GsExamPaperVersionMapper versionMapper;
    private final GsProjectMapper projectMapper;
    private final GsExamMaterialService materialService;
    private final GsAuditLogService auditLogService;

    /** 试卷列表。项目考试必须指定项目；通识考试固定只有一份 */
    public List<GsExamPaperVo> list(GsExamSpace space, Long projectId) {
        return space.run(GsExamSpace.LIST, () -> {
            if (space == GsExamSpace.PROJECT && projectId == null) {
                throw new ServiceException("项目不能为空");
            }
            List<GsExamPaper> papers = paperMapper.selectList(new LambdaQueryWrapper<GsExamPaper>()
                .eq(GsExamPaper::getScope, space.code())
                .eq(space == GsExamSpace.PROJECT, GsExamPaper::getProjectId, projectId)
                .orderByDesc(GsExamPaper::getPaperId));
            Map<Long, String> published = papers.isEmpty() ? Map.of() : versionMapper.selectList(
                new LambdaQueryWrapper<GsExamPaperVersion>()
                    .select(GsExamPaperVersion::getPaperId, GsExamPaperVersion::getVersionNo, GsExamPaperVersion::getContentHash)
                    .in(GsExamPaperVersion::getPaperId, papers.stream().map(GsExamPaper::getPaperId).toList())
                    .orderByAsc(GsExamPaperVersion::getVersionNo))
                .stream().collect(Collectors.toMap(GsExamPaperVersion::getPaperId, GsExamPaperVersion::getContentHash,
                    (older, newer) -> newer));
            return papers.stream().map(p -> toVo(p, published.get(p.getPaperId()))).toList();
        });
    }

    /** 试卷详情，含题目、正确答案和材料 */
    public GsExamPaperVo detail(GsExamSpace space, Long paperId) {
        return space.run(GsExamSpace.LIST, () -> {
            GsExamPaper p = require(space, paperId);
            GsExamPaperVersion latest = latest(p);
            GsExamPaperVo vo = toVo(p, latest == null ? null : latest.getContentHash());
            vo.setQuestions(ExamQuestions.read(p.getDraftQuestions()));
            vo.setMaterials(materialService.listSaved(paperId, GsExamMaterialService.readIds(p.getDraftMaterials()))
                .stream().map(GsExamMaterialVo::of).toList());
            return vo;
        });
    }

    /** 新建项目试卷，返回试卷编号。通识试卷由迁移脚本预置，不能新建 */
    public Long create(GsExamSpace space, GsExamPaperBo bo) {
        return space.run(GsExamSpace.EDIT, () -> {
            if (space == GsExamSpace.GLOBAL) {
                throw new ServiceException("通识考试只有一份试卷，不能新建");
            }
            requireActiveProject(projectMapper, bo.getProjectId());
            GsExamPaper p = new GsExamPaper();
            p.setPaperId(IdWorker.getId());
            p.setScope(space.code());
            p.setProjectId(bo.getProjectId());
            p.setPaperName(bo.getPaperName().strip());
            p.setPassRate(100);
            p.setMaxAttempts(0);
            p.setShuffle(false);
            p.setReusePassed(false);
            p.setDraftQuestions("[]");
            p.setDraftMaterials("[]");
            p.setDraftHash(hash(new DraftContent(List.of(), List.of(), 100, 0, false)));
            p.setLatestVersionNo(0);
            p.setStatus("0");
            paperMapper.insert(p);
            return p.getPaperId();
        });
    }

    /**
     * 把试卷当前草稿复制成目标项目下的新试卷，返回新试卷编号。新试卷未发布，与原试卷互不影响
     */
    @Transactional(rollbackFor = Exception.class)
    public Long copy(GsExamSpace space, Long paperId, GsExamPaperBo bo) {
        Long id = create(space, bo);
        return space.run(GsExamSpace.EDIT, () -> {
            GsExamPaper source = require(space, paperId);
            List<ExamQuestion> questions = ExamQuestions.read(source.getDraftQuestions());
            List<Long> materials = materialService.copy(paperId, id, GsExamMaterialService.readIds(source.getDraftMaterials()));
            paperMapper.update(null, new LambdaUpdateWrapper<GsExamPaper>()
                .eq(GsExamPaper::getPaperId, id)
                .set(GsExamPaper::getDraftQuestions, QuestionnaireJson.write(questions))
                .set(GsExamPaper::getDraftMaterials, QuestionnaireJson.write(materials))
                .set(GsExamPaper::getPassRate, source.getPassRate())
                .set(GsExamPaper::getMaxAttempts, source.getMaxAttempts())
                .set(GsExamPaper::getShuffle, source.getShuffle())
                .set(GsExamPaper::getReusePassed, source.getReusePassed())
                .set(GsExamPaper::getDraftHash, hash(new DraftContent(questions, materials, source.getPassRate(),
                    source.getMaxAttempts(), Boolean.TRUE.equals(source.getShuffle())))));
            return id;
        });
    }

    /** 保存草稿，整份覆盖。允许题目没写完，不影响已发布的版本 */
    public void saveDraft(GsExamSpace space, Long paperId, GsExamDraftBo bo) {
        space.run(GsExamSpace.EDIT, () -> {
            requireWritable(space, paperId);
            List<ExamQuestion> questions = ExamQuestions.normalizeDraft(bo.getQuestions());
            List<Long> materials = bo.getMaterialIds() == null ? List.of() : List.copyOf(bo.getMaterialIds());
            materialService.requireSaved(paperId, materials);
            boolean shuffle = Boolean.TRUE.equals(bo.getShuffle());
            boolean reuse = space == GsExamSpace.PROJECT && Boolean.TRUE.equals(bo.getReusePassed());
            paperMapper.update(null, new LambdaUpdateWrapper<GsExamPaper>()
                .eq(GsExamPaper::getPaperId, paperId)
                .set(GsExamPaper::getPaperName, bo.getPaperName().strip())
                .set(GsExamPaper::getDraftQuestions, QuestionnaireJson.write(questions))
                .set(GsExamPaper::getDraftMaterials, QuestionnaireJson.write(materials))
                .set(GsExamPaper::getPassRate, bo.getPassRate())
                .set(GsExamPaper::getMaxAttempts, bo.getMaxAttempts())
                .set(GsExamPaper::getShuffle, shuffle)
                .set(GsExamPaper::getReusePassed, reuse)
                .set(GsExamPaper::getDraftHash, hash(new DraftContent(questions, materials, bo.getPassRate(),
                    bo.getMaxAttempts(), shuffle))));
            return null;
        });
    }

    /** 发布草稿为新版本，返回版本号。已发布的版本不可改，轮次仍使用它锁定的版本 */
    @Transactional(rollbackFor = Exception.class)
    public Integer publish(GsExamSpace space, Long paperId) {
        return space.run(GsExamSpace.PUBLISH, () -> {
            GsExamPaper p = requireWritable(space, paperId);
            if ("1".equals(p.getStatus())) {
                throw new ServiceException("试卷已停用，不能发布");
            }
            List<String> problems = ExamQuestions.checkPublish(ExamQuestions.read(p.getDraftQuestions()));
            if (!problems.isEmpty()) {
                throw new ServiceException("发布检查未通过：\n" + String.join("\n", problems));
            }
            materialService.requireSaved(paperId, GsExamMaterialService.readIds(p.getDraftMaterials()));
            GsExamPaperVersion latest = latest(p);
            if (latest != null && latest.getContentHash().equals(p.getDraftHash())) {
                throw new ServiceException("内容与已发布的版本相同，无需重复发布");
            }
            int versionNo = p.getLatestVersionNo() + 1;
            // 带条件更新当作乐观锁：并发发布只有一个能推进版本号，同时要求草稿在检查后没有被改
            int rows = paperMapper.update(null, new LambdaUpdateWrapper<GsExamPaper>()
                .eq(GsExamPaper::getPaperId, paperId)
                .eq(GsExamPaper::getLatestVersionNo, p.getLatestVersionNo())
                .eq(GsExamPaper::getDraftHash, p.getDraftHash())
                .eq(GsExamPaper::getStatus, "0")
                .set(GsExamPaper::getLatestVersionNo, versionNo));
            if (rows == 0) {
                throw new ServiceException("试卷刚被其他人修改或发布，请刷新后重试");
            }
            GsExamPaperVersion v = new GsExamPaperVersion();
            v.setVersionId(IdWorker.getId());
            v.setPaperId(paperId);
            v.setVersionNo(versionNo);
            v.setQuestions(p.getDraftQuestions());
            v.setMaterials(p.getDraftMaterials());
            v.setPassRate(p.getPassRate());
            v.setMaxAttempts(p.getMaxAttempts());
            v.setShuffle(p.getShuffle());
            v.setContentHash(p.getDraftHash());
            v.setPublishedBy(LoginHelper.getUserId());
            v.setPublishedTime(new Date());
            versionMapper.insert(v);
            auditLogService.record(GsAuditLogService.BIZ_EXAM, paperId, "publish", null,
                Map.of("versionId", v.getVersionId(), "versionNo", versionNo), null);
            return versionNo;
        });
    }

    /** 启用或停用试卷 */
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(GsExamSpace space, Long paperId, String status) {
        space.run(GsExamSpace.PUBLISH, () -> {
            if (!"0".equals(status) && !"1".equals(status)) {
                throw new ServiceException("状态取值不正确");
            }
            GsExamPaper p = requireWritable(space, paperId);
            paperMapper.update(null, new LambdaUpdateWrapper<GsExamPaper>()
                .eq(GsExamPaper::getPaperId, paperId).set(GsExamPaper::getStatus, status));
            auditLogService.record(GsAuditLogService.BIZ_EXAM, paperId, "status",
                Map.of("status", p.getStatus()), Map.of("status", status), null);
            return null;
        });
    }

    /** 删除从未发布过的项目试卷。发布过的只能停用，历史考试要能追溯 */
    public void remove(GsExamSpace space, Long paperId) {
        space.run(GsExamSpace.EDIT, () -> {
            requireWritable(space, paperId);
            if (space == GsExamSpace.GLOBAL) {
                throw new ServiceException("通识考试试卷不能删除");
            }
            int rows = paperMapper.delete(new LambdaQueryWrapper<GsExamPaper>()
                .eq(GsExamPaper::getPaperId, paperId).eq(GsExamPaper::getLatestVersionNo, 0));
            if (rows == 0) {
                throw new ServiceException("试卷已发布过，只能停用");
            }
            return null;
        });
    }

    /** 已发布的版本，新的在前 */
    public List<GsExamVersionVo> versions(GsExamSpace space, Long paperId) {
        return space.run(GsExamSpace.LIST, () -> {
            require(space, paperId);
            return versionMapper.selectList(new LambdaQueryWrapper<GsExamPaperVersion>()
                .eq(GsExamPaperVersion::getPaperId, paperId).orderByDesc(GsExamPaperVersion::getVersionNo))
                .stream().map(v -> {
                    GsExamVersionVo vo = new GsExamVersionVo();
                    vo.setVersionId(v.getVersionId());
                    vo.setVersionNo(v.getVersionNo());
                    vo.setQuestionCount(ExamQuestions.read(v.getQuestions()).size());
                    vo.setMaterialCount(GsExamMaterialService.readIds(v.getMaterials()).size());
                    vo.setPassRate(v.getPassRate());
                    vo.setMaxAttempts(v.getMaxAttempts());
                    vo.setShuffle(v.getShuffle());
                    vo.setPublishedTime(v.getPublishedTime());
                    return vo;
                }).toList();
        });
    }

    GsExamPaper require(GsExamSpace space, Long paperId) {
        GsExamPaper p = paperMapper.selectById(paperId);
        // 归属不符按不存在处理，避免用项目接口操作通识试卷
        if (p == null || !space.code().equals(p.getScope())) {
            throw new ServiceException(NOT_FOUND);
        }
        return p;
    }

    /** 后台写操作要求试卷所属项目尚未归档，通识考试没有项目限制。 */
    GsExamPaper requireWritable(GsExamSpace space, Long paperId) {
        GsExamPaper p = require(space, paperId);
        if (space == GsExamSpace.PROJECT) {
            requireActiveProject(projectMapper, p.getProjectId());
        }
        return p;
    }

    private GsExamPaperVersion latest(GsExamPaper p) {
        return p.getLatestVersionNo() == 0 ? null : versionMapper.selectOne(new LambdaQueryWrapper<GsExamPaperVersion>()
            .eq(GsExamPaperVersion::getPaperId, p.getPaperId())
            .eq(GsExamPaperVersion::getVersionNo, p.getLatestVersionNo()), false);
    }

    static void requireActiveProject(GsProjectMapper projectMapper, Long projectId) {
        GsProject project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new ServiceException("项目不存在");
        }
        if ("1".equals(project.getStatus())) {
            throw new ServiceException("项目已归档，考试试卷只能查看");
        }
    }

    private static String hash(DraftContent content) {
        return QuestionnaireJson.hash(QuestionnaireJson.MAPPER.valueToTree(content));
    }

    private static GsExamPaperVo toVo(GsExamPaper p, String publishedHash) {
        GsExamPaperVo vo = new GsExamPaperVo();
        vo.setPaperId(p.getPaperId());
        vo.setScope(p.getScope());
        vo.setProjectId(p.getProjectId());
        vo.setPaperName(p.getPaperName());
        vo.setPassRate(p.getPassRate());
        vo.setMaxAttempts(p.getMaxAttempts());
        vo.setShuffle(p.getShuffle());
        vo.setReusePassed(p.getReusePassed());
        vo.setLatestVersionNo(p.getLatestVersionNo());
        vo.setChanged(publishedHash != null && !publishedHash.equals(p.getDraftHash()));
        vo.setStatus(p.getStatus());
        vo.setUpdateTime(p.getUpdateTime());
        return vo;
    }
}
