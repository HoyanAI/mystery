package org.dromara.gs.report.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.report.GsReportFileRules;
import org.dromara.gs.report.GsReportFileStatus;
import org.dromara.gs.report.domain.GsReportFile;
import org.dromara.gs.report.domain.GsReportFileVersion;
import org.dromara.gs.report.domain.vo.GsReportFileVo;
import org.dromara.gs.report.domain.vo.GsReportUrlVo;
import org.dromara.gs.report.mapper.GsReportFileMapper;
import org.dromara.gs.report.mapper.GsReportFileVersionMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 上传的报告：员工上传（新报告或已有报告的新版本）、发布、撤下，客户与员工取文件地址。
 * <ul>
 * <li>存储写在事务外，插记录失败时删除对象；对象键含版本号，同一版本号只会被一次成功的占位写入；</li>
 * <li>给已有报告传新版本：先用“版本号加一”的条件更新占位（并发的第二个请求更新不到，报状态已变化），
 * 再写存储、插版本记录，任一步失败按条件还原；</li>
 * <li>新版本上传后状态回到草稿，需要重新发布，未经确认的新稿不会直接对客户可见；</li>
 * <li>状态变更都带当前状态条件并写审计。</li>
 * </ul>
 *
 * @author jin
 */
@Slf4j
@Service
public class GsReportFileService {

    private static final Duration URL_TTL = Duration.ofHours(1);

    private final GsReportAccess access;
    private final GsReportFileMapper fileMapper;
    private final GsReportFileVersionMapper versionMapper;
    private final GsTaskMapper taskMapper;
    private final GsObjectStore store;
    private final GsAuditLogService auditLogService;
    private final TransactionTemplate tx;

    public GsReportFileService(GsReportAccess access, GsReportFileMapper fileMapper, GsReportFileVersionMapper versionMapper,
                               GsTaskMapper taskMapper, GsObjectStore store, GsAuditLogService auditLogService,
                               PlatformTransactionManager transactionManager) {
        this.access = access;
        this.fileMapper = fileMapper;
        this.versionMapper = versionMapper;
        this.taskMapper = taskMapper;
        this.store = store;
        this.auditLogService = auditLogService;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ---------------------------------------------------------------- 管理

    /** 某任务的上传报告，带版本列表（员工） */
    public List<GsReportFileVo> list(Long taskId) {
        requireStaff();
        if (taskId == null || taskMapper.selectById(taskId) == null) {
            throw new ServiceException("任务不存在");
        }
        List<GsReportFile> files = fileMapper.selectList(new LambdaQueryWrapper<GsReportFile>()
            .eq(GsReportFile::getTaskId, taskId).orderByAsc(GsReportFile::getFileId));
        Map<Long, List<GsReportFileVersion>> versions = new HashMap<>();
        if (!files.isEmpty()) {
            for (GsReportFileVersion v : versionMapper.selectList(new LambdaQueryWrapper<GsReportFileVersion>()
                .in(GsReportFileVersion::getFileId, files.stream().map(GsReportFile::getFileId).toList())
                .orderByDesc(GsReportFileVersion::getVersionNo))) {
                versions.computeIfAbsent(v.getFileId(), k -> new ArrayList<>()).add(v);
            }
        }
        List<GsReportFileVo> list = new ArrayList<>();
        for (GsReportFile f : files) {
            list.add(toVo(f, versions.getOrDefault(f.getFileId(), List.of())));
        }
        return list;
    }

    /**
     * 上传。fileId 为空新建报告（版本 1，草稿），否则给已有报告传新版本（标题可不传，传了则更新）
     */
    public GsReportFileVo upload(Long taskId, String title, Long fileId, MultipartFile file) {
        requireStaff();
        String tenantId = GsTenantGuard.requireBrandTenant();
        if (taskId == null) {
            throw new ServiceException("任务编号不能为空");
        }
        if (file == null || file.isEmpty()) {
            throw new ServiceException("文件不能为空");
        }
        GsTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("任务不存在");
        }
        if (GsTaskStatus.CANCELLED.equals(task.getStatus())) {
            throw new ServiceException("任务已取消，不能上传报告");
        }
        String ext = GsReportFileRules.validateFile(file.getOriginalFilename(), file.getSize(), readHead(file));
        String contentType = GsReportFileRules.contentTypeOf(ext);
        String fileName = displayName(file.getOriginalFilename());
        return fileId == null
            ? createFile(tenantId, taskId, title, file, ext, contentType, fileName)
            : addVersion(tenantId, taskId, fileId, title, file, ext, contentType, fileName);
    }

    private GsReportFileVo createFile(String tenantId, Long taskId, String title, MultipartFile file, String ext,
                                      String contentType, String fileName) {
        String normalizedTitle = GsReportFileRules.normalizeTitle(title);
        long newId = IdWorker.getId();
        String key = GsReportFileRules.objectKey(tenantId, taskId, newId, 1, ext);
        putObject(key, file, contentType);
        try {
            return tx.execute(s -> {
                GsReportFile f = new GsReportFile();
                f.setFileId(newId);
                f.setTenantId(tenantId);
                f.setTaskId(taskId);
                f.setTitle(normalizedTitle);
                f.setStatus(GsReportFileRules.statusAfterUpload());
                f.setCurrentVersion(1);
                fileMapper.insert(f);
                GsReportFileVersion v = insertVersion(tenantId, newId, 1, key, contentType, fileName, file.getSize());
                auditLogService.record(GsAuditLogService.BIZ_REPORT_FILE, newId, "upload", null,
                    Map.of("title", normalizedTitle, "versionNo", 1, "status", f.getStatus()), null);
                return toVo(f, List.of(v));
            });
        } catch (RuntimeException e) {
            deleteQuietly(key);
            throw e;
        }
    }

    private GsReportFileVo addVersion(String tenantId, Long taskId, Long fileId, String title, MultipartFile file, String ext,
                                      String contentType, String fileName) {
        GsReportFile f = fileMapper.selectById(fileId);
        if (f == null || !taskId.equals(f.getTaskId())) {
            throw new ServiceException(GsReportAccess.NOT_FOUND);
        }
        String newTitle = StrUtil.isBlank(title) ? null : GsReportFileRules.normalizeTitle(title);
        int old = f.getCurrentVersion();
        int next = old + 1;
        String oldStatus = f.getStatus();
        String oldTitle = f.getTitle();
        // 占位：版本号加一并回到草稿；条件带上旧版本号和旧状态，并发或已被发布、撤下时更新不到
        int rows = fileMapper.update(null, new LambdaUpdateWrapper<GsReportFile>()
            .eq(GsReportFile::getFileId, fileId)
            .eq(GsReportFile::getCurrentVersion, old)
            .eq(GsReportFile::getStatus, oldStatus)
            .set(GsReportFile::getCurrentVersion, next)
            .set(GsReportFile::getStatus, GsReportFileRules.statusAfterUpload())
            .set(newTitle != null, GsReportFile::getTitle, newTitle));
        if (rows == 0) {
            throw new ServiceException(GsTaskTransitionService.STALE);
        }
        String key = GsReportFileRules.objectKey(tenantId, taskId, fileId, next, ext);
        try {
            putObject(key, file, contentType);
            return tx.execute(s -> {
                GsReportFileVersion v = insertVersion(tenantId, fileId, next, key, contentType, fileName, file.getSize());
                auditLogService.record(GsAuditLogService.BIZ_REPORT_FILE, fileId, "upload_version",
                    Map.of("versionNo", old, "status", oldStatus),
                    Map.of("versionNo", next, "status", GsReportFileRules.statusAfterUpload()), null);
                GsReportFile now = fileMapper.selectById(fileId);
                return toVo(now, versionsOf(fileId, v));
            });
        } catch (RuntimeException e) {
            deleteQuietly(key);
            revert(fileId, next, old, oldStatus, oldTitle);
            throw e;
        }
    }

    /** 占位后失败：仅当当前版本号仍是占位的版本号时还原 */
    private void revert(Long fileId, int next, int old, String oldStatus, String oldTitle) {
        try {
            fileMapper.update(null, new LambdaUpdateWrapper<GsReportFile>()
                .eq(GsReportFile::getFileId, fileId).eq(GsReportFile::getCurrentVersion, next)
                .set(GsReportFile::getCurrentVersion, old)
                .set(GsReportFile::getStatus, oldStatus)
                .set(GsReportFile::getTitle, oldTitle));
        } catch (RuntimeException e) {
            log.warn("上传报告占位还原失败 fileId={}：{}", fileId, e.getMessage());
        }
    }

    private List<GsReportFileVersion> versionsOf(Long fileId, GsReportFileVersion justInserted) {
        List<GsReportFileVersion> list = versionMapper.selectList(new LambdaQueryWrapper<GsReportFileVersion>()
            .eq(GsReportFileVersion::getFileId, fileId).orderByDesc(GsReportFileVersion::getVersionNo));
        return list.isEmpty() ? List.of(justInserted) : list;
    }

    private GsReportFileVersion insertVersion(String tenantId, Long fileId, int versionNo, String key, String contentType,
                                              String fileName, long size) {
        GsReportFileVersion v = new GsReportFileVersion();
        v.setId(IdWorker.getId());
        v.setTenantId(tenantId);
        v.setFileId(fileId);
        v.setVersionNo(versionNo);
        v.setObjectKey(key);
        v.setStore(store.mode());
        v.setFileName(fileName);
        v.setContentType(contentType);
        v.setFileSize(size);
        versionMapper.insert(v);
        return v;
    }

    /** 发布最新版本：任务已放行、状态带条件 */
    public GsReportFileVo publish(Long fileId) {
        requireStaff();
        return tx.execute(s -> {
            GsReportFile f = requireFile(fileId);
            GsTask task = taskMapper.selectById(f.getTaskId());
            GsReportFileRules.requirePublishable(task == null ? null : task.getStatus(), f.getStatus(), f.getCurrentVersion());
            GsReportFileVersion v = versionMapper.selectOne(new LambdaQueryWrapper<GsReportFileVersion>()
                .eq(GsReportFileVersion::getFileId, fileId).eq(GsReportFileVersion::getVersionNo, f.getCurrentVersion()), false);
            if (v == null) {
                throw new ServiceException("最新版本的文件记录缺失，请重新上传");
            }
            Date now = new Date();
            int rows = fileMapper.update(null, new LambdaUpdateWrapper<GsReportFile>()
                .eq(GsReportFile::getFileId, fileId)
                .eq(GsReportFile::getStatus, f.getStatus())
                .eq(GsReportFile::getCurrentVersion, f.getCurrentVersion())
                .set(GsReportFile::getStatus, GsReportFileStatus.PUBLISHED)
                .set(GsReportFile::getPublishedTime, now));
            if (rows == 0) {
                throw new ServiceException(GsTaskTransitionService.STALE);
            }
            auditLogService.record(GsAuditLogService.BIZ_REPORT_FILE, fileId, "publish",
                Map.of("status", f.getStatus()), Map.of("status", GsReportFileStatus.PUBLISHED, "versionNo", f.getCurrentVersion()), null);
            return detail(fileId);
        });
    }

    /** 撤下：只有已发布的才能撤下 */
    public GsReportFileVo withdraw(Long fileId) {
        requireStaff();
        return tx.execute(s -> {
            GsReportFile f = requireFile(fileId);
            GsReportFileRules.requireWithdrawable(f.getStatus());
            int rows = fileMapper.update(null, new LambdaUpdateWrapper<GsReportFile>()
                .eq(GsReportFile::getFileId, fileId)
                .eq(GsReportFile::getStatus, GsReportFileStatus.PUBLISHED)
                .set(GsReportFile::getStatus, GsReportFileStatus.WITHDRAWN));
            if (rows == 0) {
                throw new ServiceException(GsTaskTransitionService.STALE);
            }
            auditLogService.record(GsAuditLogService.BIZ_REPORT_FILE, fileId, "withdraw",
                Map.of("status", GsReportFileStatus.PUBLISHED), Map.of("status", GsReportFileStatus.WITHDRAWN), null);
            return detail(fileId);
        });
    }

    private GsReportFileVo detail(Long fileId) {
        GsReportFile f = requireFile(fileId);
        return toVo(f, versionMapper.selectList(new LambdaQueryWrapper<GsReportFileVersion>()
            .eq(GsReportFileVersion::getFileId, fileId).orderByDesc(GsReportFileVersion::getVersionNo)));
    }

    // ---------------------------------------------------------------- 取文件

    /**
     * 校验并返回可访问的版本。员工可取任意版本（默认当前版本）；客户须能看这家店的标准报告
     * （门店在授权范围内、任务已放行），且只能取已发布报告的当前版本
     */
    public GsReportFileVersion requireAccessibleVersion(Long fileId, Integer versionNo) {
        GsReportAccess.Scope scope = access.scope();
        GsReportFile f = fileId == null ? null : fileMapper.selectById(fileId);
        if (f == null) {
            throw new ServiceException(GsReportAccess.NOT_FOUND);
        }
        int use;
        if (scope.staff()) {
            use = versionNo != null ? versionNo : f.getCurrentVersion();
        } else {
            access.requireReleasedTask(f.getTaskId(), scope);
            if (!GsReportFileStatus.PUBLISHED.equals(f.getStatus())) {
                throw new ServiceException(GsReportAccess.NOT_FOUND);
            }
            if (versionNo != null && !versionNo.equals(f.getCurrentVersion())) {
                throw new ServiceException("只能查看报告的当前版本");
            }
            use = f.getCurrentVersion();
        }
        GsReportFileVersion v = versionMapper.selectOne(new LambdaQueryWrapper<GsReportFileVersion>()
            .eq(GsReportFileVersion::getFileId, fileId).eq(GsReportFileVersion::getVersionNo, use), false);
        if (v == null) {
            throw new ServiceException("报告版本不存在");
        }
        return v;
    }

    /** 文件地址：S3 为预签名地址（1 小时），本地模式为 {@code /gs/report/files/{fileId}/content} */
    public GsReportUrlVo url(Long fileId, Integer versionNo) {
        GsReportFileVersion v = requireAccessibleVersion(fileId, versionNo);
        if (!store.mode().equals(v.getStore())) {
            throw new ServiceException("报告文件暂不可用");
        }
        String url = store.presignDownload(v.getObjectKey(), URL_TTL);
        GsReportUrlVo vo = new GsReportUrlVo();
        vo.setUrl(url != null ? url : "/gs/report/files/" + fileId + "/content?versionNo=" + v.getVersionNo());
        vo.setFileName(v.getFileName());
        vo.setContentType(v.getContentType());
        vo.setInline(GsReportFileRules.previewable(v.getContentType()));
        vo.setVersionNo(v.getVersionNo());
        return vo;
    }

    // ---------------------------------------------------------------- 工具

    private void requireStaff() {
        if (!access.scope().staff()) {
            throw new ServiceException("仅内部员工可以管理上传的报告");
        }
    }

    private GsReportFile requireFile(Long fileId) {
        GsReportFile f = fileId == null ? null : fileMapper.selectById(fileId);
        if (f == null) {
            throw new ServiceException(GsReportAccess.NOT_FOUND);
        }
        return f;
    }

    private void putObject(String key, MultipartFile file, String contentType) {
        try (InputStream in = file.getInputStream()) {
            store.put(key, in, file.getSize(), contentType);
        } catch (IOException e) {
            deleteQuietly(key);
            throw new ServiceException("文件保存失败，请重试");
        } catch (RuntimeException e) {
            deleteQuietly(key);
            throw e;
        }
    }

    private static byte[] readHead(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(GsReportFileRules.HEAD_LENGTH);
        } catch (IOException e) {
            throw new ServiceException("文件读取失败，请重试");
        }
    }

    private void deleteQuietly(String key) {
        try {
            store.delete(key);
        } catch (RuntimeException e) {
            log.warn("上传报告对象清理失败 {}：{}", key, e.getMessage());
        }
    }

    /** 展示用文件名：去掉路径，最长 255 */
    static String displayName(String original) {
        String n = original == null ? "" : original.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).trim();
        if (n.isEmpty()) {
            n = "report";
        }
        return n.length() > 255 ? n.substring(n.length() - 255) : n;
    }

    private static GsReportFileVo toVo(GsReportFile f, List<GsReportFileVersion> versions) {
        GsReportFileVo vo = new GsReportFileVo();
        vo.setFileId(f.getFileId());
        vo.setTaskId(f.getTaskId());
        vo.setTitle(f.getTitle());
        vo.setStatus(f.getStatus());
        vo.setCurrentVersion(f.getCurrentVersion());
        vo.setPublishedTime(f.getPublishedTime());
        vo.setCreateTime(f.getCreateTime());
        for (GsReportFileVersion v : versions) {
            GsReportFileVo.VersionRow row = new GsReportFileVo.VersionRow();
            row.setVersionNo(v.getVersionNo());
            row.setFileName(v.getFileName());
            row.setContentType(v.getContentType());
            row.setFileSize(v.getFileSize());
            row.setCreateBy(v.getCreateBy());
            row.setCreateTime(v.getCreateTime());
            vo.getVersions().add(row);
        }
        return vo;
    }
}
