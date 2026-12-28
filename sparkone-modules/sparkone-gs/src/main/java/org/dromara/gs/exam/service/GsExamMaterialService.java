package org.dromara.gs.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.attachment.GsAttachmentRules;
import org.dromara.gs.attachment.domain.vo.GsPartUrlVo;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.exam.GsExamMaterialRules;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.GsExamMaterial;
import org.dromara.gs.exam.domain.GsExamPaper;
import org.dromara.gs.exam.domain.bo.GsExamMaterialInitBo;
import org.dromara.gs.exam.domain.vo.GsExamMaterialVo;
import org.dromara.gs.exam.mapper.GsExamMaterialMapper;
import org.dromara.gs.exam.mapper.GsExamPaperMapper;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.mapper.GsProjectMapper;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 培训材料上传（后台）。视频常超过普通表单上传的 50 MB 上限，所以走对象存储分片直传。
 * 材料上传后不再修改；从草稿里移除只是不再引用，已发布的版本仍能看到它
 *
 * @author jin
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class GsExamMaterialService {

    private static final Duration PART_URL_TTL = Duration.ofHours(2);
    private static final Duration VIEW_URL_TTL = Duration.ofHours(1);
    private static final TypeReference<List<Long>> IDS = new TypeReference<>() {
    };

    private final GsExamMaterialMapper materialMapper;
    private final GsExamPaperMapper paperMapper;
    private final GsProjectMapper projectMapper;
    private final GsObjectStore store;

    static List<Long> readIds(String json) {
        return json == null || json.isBlank() ? List.of() : QuestionnaireJson.MAPPER.readValue(json, IDS);
    }

    /** 初始化上传，返回材料编号与分片信息 */
    public GsExamMaterialVo init(GsExamSpace space, Long paperId, GsExamMaterialInitBo bo) {
        return space.run(GsExamSpace.EDIT, () -> {
            requirePaper(space, paperId, true);
            String fileName = bo.getFileName().strip();
            String contentType = bo.getContentType().strip();
            String ext = GsExamMaterialRules.validate(fileName, contentType, bo.getFileSize());
            long id = IdWorker.getId();
            // 路径只含编号和固定文件名，不用用户给的文件名
            String key = "gs/" + TenantHelper.getTenantId() + "/exam/" + paperId + "/" + id + "/file." + ext;
            GsExamMaterial m = new GsExamMaterial();
            m.setMaterialId(id);
            m.setPaperId(paperId);
            m.setTitle(bo.getTitle().strip());
            m.setKind(GsExamMaterialRules.kindOf(fileName));
            m.setFileName(fileName);
            m.setContentType(contentType);
            m.setFileSize(bo.getFileSize());
            m.setPartSize(GsAttachmentRules.PART_SIZE);
            m.setPartCount((int) ((bo.getFileSize() + GsAttachmentRules.PART_SIZE - 1) / GsAttachmentRules.PART_SIZE));
            m.setObjectKey(key);
            m.setStore(store.mode());
            m.setStatus(GsExamMaterialRules.UPLOADING);
            m.setUploadId(store.initiate(key, contentType));
            try {
                materialMapper.insert(m);
            } catch (RuntimeException e) {
                try {
                    store.abort(key, m.getUploadId());
                } catch (RuntimeException abort) {
                    log.warn("放弃培训材料 {} 的分片失败：{}", id, abort.getMessage());
                }
                throw e;
            }
            return GsExamMaterialVo.of(m);
        });
    }

    /** 取分片上传地址。S3 为预签名绝对地址；local 模式为服务内相对地址 */
    public List<GsPartUrlVo> partUrls(GsExamSpace space, Long materialId, List<Integer> partNumbers) {
        return space.run(GsExamSpace.EDIT, () -> {
            GsExamMaterial m = requireUploading(space, materialId);
            List<GsPartUrlVo> urls = new ArrayList<>();
            for (Integer n : partNumbers) {
                requirePart(m, n);
                String url = store.presignPart(m.getObjectKey(), m.getUploadId(), n, PART_URL_TTL);
                GsPartUrlVo vo = new GsPartUrlVo();
                vo.setPartNumber(n);
                vo.setUrl(url != null ? url : path(space, materialId) + "/parts/" + n);
                urls.add(vo);
            }
            return urls;
        });
    }

    /** 合并分片并核对大小和文件头。已完成的重复调用直接返回；中途失败可以重试 */
    public GsExamMaterialVo complete(GsExamSpace space, Long materialId) {
        return space.run(GsExamSpace.EDIT, () -> {
            GsExamMaterial m = require(space, materialId, true);
            if (GsExamMaterialRules.SAVED.equals(m.getStatus())) {
                return GsExamMaterialVo.of(m);
            }
            requireUploading(m);
            if (!store.exists(m.getObjectKey())) {
                List<GsObjectStore.StoredPart> parts = store.listParts(m.getObjectKey(), m.getUploadId());
                requireAllParts(m, parts);
                try {
                    store.complete(m.getObjectKey(), m.getUploadId(), parts);
                } catch (RuntimeException e) {
                    // 并发重试时另一次已合并完成就继续，否则抛出
                    if (!store.exists(m.getObjectKey())) {
                        throw e;
                    }
                }
            }
            boolean ok = GsAttachmentRules.matchesHeader(GsAttachmentRules.extension(m.getFileName()),
                store.readHead(m.getObjectKey(), GsAttachmentRules.HEAD_LENGTH));
            m.setStatus(ok ? GsExamMaterialRules.SAVED : GsExamMaterialRules.INVALID);
            materialMapper.update(null, new LambdaUpdateWrapper<GsExamMaterial>()
                .eq(GsExamMaterial::getMaterialId, materialId)
                .eq(GsExamMaterial::getStatus, GsExamMaterialRules.UPLOADING)
                .set(GsExamMaterial::getStatus, m.getStatus()));
            if (!ok) {
                store.delete(m.getObjectKey());
                throw new ServiceException("文件内容与格式不符，请重新选择文件");
            }
            return GsExamMaterialVo.of(m);
        });
    }

    /** 后台预览地址。S3 为预签名地址；local 模式为服务内相对地址 */
    public String url(GsExamSpace space, Long materialId) {
        return space.run(GsExamSpace.LIST, () -> {
            GsExamMaterial m = requireSavedOne(space, materialId);
            String url = store.presignDownload(m.getObjectKey(), VIEW_URL_TTL);
            return url != null ? url : path(space, materialId) + "/content";
        });
    }

    /** 查看地址，本地存储返回 null。调用方负责检查访问权限 */
    String presign(GsExamMaterial m) {
        if (!store.mode().equals(m.getStore())) {
            throw new ServiceException("培训材料暂不可用");
        }
        return store.presignDownload(m.getObjectKey(), VIEW_URL_TTL);
    }

    /** 供本地存储的内容接口使用：检查与 {@link #url} 一致 */
    public GsExamMaterial requireViewable(GsExamSpace space, Long materialId) {
        return space.run(GsExamSpace.LIST, () -> requireSavedOne(space, materialId));
    }

    /** 供本地存储的分片接口使用：检查与 {@link #partUrls} 一致 */
    public GsExamMaterial requireWritablePart(GsExamSpace space, Long materialId, int partNumber) {
        return space.run(GsExamSpace.EDIT, () -> {
            GsExamMaterial m = requireUploading(space, materialId);
            requirePart(m, partNumber);
            return m;
        });
    }

    /** 按给定顺序返回试卷下已保存的材料。必须在试卷所属租户里调用 */
    List<GsExamMaterial> listSaved(Long paperId, List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, GsExamMaterial> found = materialMapper.selectList(new LambdaQueryWrapper<GsExamMaterial>()
                .eq(GsExamMaterial::getPaperId, paperId)
                .eq(GsExamMaterial::getStatus, GsExamMaterialRules.SAVED)
                .in(GsExamMaterial::getMaterialId, ids))
            .stream().collect(Collectors.toMap(GsExamMaterial::getMaterialId, Function.identity()));
        return ids.stream().map(found::get).filter(m -> m != null).toList();
    }

    /** 复制到另一份试卷：只新增记录，与原材料共用同一个存储文件。已保存的材料文件从不删除，所以可以共用 */
    List<Long> copy(Long fromPaperId, Long toPaperId, List<Long> ids) {
        List<Long> result = new ArrayList<>();
        for (GsExamMaterial s : listSaved(fromPaperId, ids)) {
            GsExamMaterial m = new GsExamMaterial();
            m.setMaterialId(IdWorker.getId());
            m.setPaperId(toPaperId);
            m.setTitle(s.getTitle());
            m.setKind(s.getKind());
            m.setFileName(s.getFileName());
            m.setContentType(s.getContentType());
            m.setFileSize(s.getFileSize());
            m.setPartSize(s.getPartSize());
            m.setPartCount(s.getPartCount());
            m.setObjectKey(s.getObjectKey());
            m.setStore(s.getStore());
            m.setStatus(s.getStatus());
            materialMapper.insert(m);
            result.add(m.getMaterialId());
        }
        return result;
    }

    /** 要求这些材料都属于该试卷且已上传完成。必须在试卷所属租户里调用 */
    void requireSaved(Long paperId, List<Long> ids) {
        if (ids.size() > GsExamMaterialRules.MAX_COUNT) {
            throw new ServiceException("一份试卷最多 " + GsExamMaterialRules.MAX_COUNT + " 份培训材料");
        }
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new ServiceException("培训材料重复");
        }
        if (listSaved(paperId, ids).size() != ids.size()) {
            throw new ServiceException("培训材料不存在或还没有上传完成");
        }
    }

    private static String path(GsExamSpace space, Long materialId) {
        return "/gs/exam/" + space.code() + "/materials/" + materialId;
    }

    private void requirePaper(GsExamSpace space, Long paperId, boolean writable) {
        GsExamPaper p = paperMapper.selectById(paperId);
        if (p == null || !space.code().equals(p.getScope())) {
            throw new ServiceException("试卷不存在");
        }
        if (writable && space == GsExamSpace.PROJECT) {
            GsExamPaperService.requireActiveProject(projectMapper, p.getProjectId());
        }
    }

    private GsExamMaterial require(GsExamSpace space, Long materialId, boolean writable) {
        GsExamMaterial m = materialMapper.selectById(materialId);
        if (m == null) {
            throw new ServiceException("培训材料不存在");
        }
        requirePaper(space, m.getPaperId(), writable);
        if (!store.mode().equals(m.getStore())) {
            throw new ServiceException("培训材料暂不可用");
        }
        return m;
    }

    private GsExamMaterial requireSavedOne(GsExamSpace space, Long materialId) {
        GsExamMaterial m = require(space, materialId, false);
        if (!GsExamMaterialRules.SAVED.equals(m.getStatus())) {
            throw new ServiceException("培训材料还没有上传完成");
        }
        return m;
    }

    private GsExamMaterial requireUploading(GsExamSpace space, Long materialId) {
        GsExamMaterial m = require(space, materialId, true);
        requireUploading(m);
        return m;
    }

    private static void requireUploading(GsExamMaterial m) {
        if (!GsExamMaterialRules.UPLOADING.equals(m.getStatus())) {
            throw new ServiceException("该材料不在上传中，请重新上传");
        }
    }

    private static void requirePart(GsExamMaterial m, Integer n) {
        if (n == null || n < 1 || n > m.getPartCount()) {
            throw new ServiceException("分片号超出范围（1 到 " + m.getPartCount() + "）");
        }
    }

    /** 分片必须齐全，且每片大小与声明的文件大小对得上 */
    static void requireAllParts(GsExamMaterial m, List<GsObjectStore.StoredPart> parts) {
        Map<Integer, Long> sizes = parts.stream().collect(Collectors.toMap(GsObjectStore.StoredPart::partNumber,
            GsObjectStore.StoredPart::size, (a, b) -> b));
        for (int n = 1; n <= m.getPartCount(); n++) {
            long expected = n < m.getPartCount() ? m.getPartSize()
                : m.getFileSize() - (long) (m.getPartCount() - 1) * m.getPartSize();
            Long size = sizes.get(n);
            if (size == null || size != expected) {
                throw new ServiceException("分片 " + n + " 缺失或大小不对，请重新上传");
            }
        }
        if (sizes.size() != m.getPartCount()) {
            throw new ServiceException("存在多余的分片，请重新上传");
        }
    }
}
