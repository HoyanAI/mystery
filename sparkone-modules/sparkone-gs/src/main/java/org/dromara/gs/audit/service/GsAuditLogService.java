package org.dromara.gs.audit.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.audit.mapper.GsAuditLogMapper;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;

/**
 * 审计日志写入。只增不改；写入与业务在同一个事务里，业务回滚日志也回滚。
 * 调用方负责先进入正确的租户上下文（TenantEntity 的租户编号由框架填充）
 *
 * @author jin
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class GsAuditLogService {

    public static final String BIZ_ROUND = "round";
    public static final String BIZ_TASK = "task";
    public static final String BIZ_PRICE = "price";
    public static final String BIZ_CONFIG = "config";
    public static final String BIZ_INVITATION = "invitation";
    public static final String BIZ_ADMISSION = "admission";
    public static final String BIZ_SHEET = "sheet";
    public static final String BIZ_REPORT_FILE = "report_file";
    public static final String BIZ_APPEAL = "appeal";
    public static final String BIZ_SETTLEMENT = "settlement";
    public static final String BIZ_EXAM = "exam";

    private final GsAuditLogMapper auditLogMapper;

    /** 退给访问员时当前步骤会清空。补正交卷时从最近一次退回记录区分 CK 和 QC。 */
    public String lastVisitorReturnStatus(Long taskId) {
        GsAuditLog log = auditLogMapper.selectOne(new LambdaQueryWrapper<GsAuditLog>()
            .select(GsAuditLog::getBeforeValue)
            .eq(GsAuditLog::getBizType, BIZ_TASK)
            .eq(GsAuditLog::getBizId, taskId)
            .eq(GsAuditLog::getAction, "return_visitor")
            .orderByDesc(GsAuditLog::getOperTime, GsAuditLog::getLogId)
            .last("limit 1"));
        var before = log == null ? null : QuestionnaireJson.read(log.getBeforeValue());
        return before == null ? null : before.path("status").asString("");
    }

    /**
     * 记录一条审计日志
     *
     * @param bizType 业务类型
     * @param bizId   业务编号
     * @param action  动作
     * @param before  变更前（对象或 Map，可空）
     * @param after   变更后（可空）
     * @param reason  原因（可空）
     */
    public void record(String bizType, Long bizId, String action, Object before, Object after, String reason) {
        auditLogMapper.insert(build(bizType, bizId, action, before, after, reason));
    }

    /**
     * 对多个业务对象写同一动作的日志（例如发布时给每个任务记一条创建日志）
     */
    public void recordAll(String bizType, Collection<Long> bizIds, String action, Object before, Object after, String reason) {
        if (bizIds == null || bizIds.isEmpty()) {
            return;
        }
        List<GsAuditLog> list = new ArrayList<>(bizIds.size());
        for (Long bizId : bizIds) {
            list.add(build(bizType, bizId, action, before, after, reason));
        }
        auditLogMapper.insertBatch(list, 500);
    }

    private GsAuditLog build(String bizType, Long bizId, String action, Object before, Object after, String reason) {
        GsAuditLog entry = new GsAuditLog();
        entry.setBizType(bizType);
        entry.setBizId(bizId);
        entry.setAction(action);
        entry.setBeforeValue(before == null ? null : QuestionnaireJson.write(before));
        entry.setAfterValue(after == null ? null : QuestionnaireJson.write(after));
        entry.setReason(reason);
        entry.setOperator(currentUserId());
        entry.setOperTime(new Date());
        return entry;
    }

    private static Long currentUserId() {
        try {
            return LoginHelper.getUserId();
        } catch (Exception e) {
            // 系统触发（事件监听等）没有登录人
            return null;
        }
    }
}
