package org.dromara.gs.mail.service;

import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.mail.utils.MailUtils;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.mail.domain.GsMailLog;
import org.dromara.gs.mail.mapper.GsMailLogMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Date;

/**
 * 邮件发送与记录。
 * <p>
 * {@code mail.enabled=true} 时用公共邮件模块真实发送；否则 {@code gs.mail.mock=true}（仅开发、测试环境）时只写记录、状态 mocked；
 * 两者都不满足时报错“邮件服务未配置”。每次发送都写一条 gs_mail_log（租户级，写入时的租户上下文即归属租户）。
 * 正文一律按纯文本发送，不当作 HTML。
 * 记录用独立事务（REQUIRES_NEW）写入：业务事务提交后的回调里原事务已不可再写，业务回滚也不应带走发送记录。
 *
 * @author jin
 */
@Slf4j
@Service
public class GsMailService {

    public static final String STATUS_SENT = "sent";
    public static final String STATUS_MOCKED = "mocked";
    public static final String STATUS_FAILED = "failed";

    private static final int MAX_ERROR = 500;
    private static final int MAX_SUBJECT = 200;

    private final GsMailLogMapper mailLogMapper;
    private final TransactionTemplate logTx;
    private final boolean mailEnabled;
    private final boolean mock;

    public GsMailService(GsMailLogMapper mailLogMapper, PlatformTransactionManager transactionManager,
                         @Value("${mail.enabled:false}") boolean mailEnabled,
                         @Value("${gs.mail.mock:false}") boolean mock) {
        this.mailLogMapper = mailLogMapper;
        this.logTx = new TransactionTemplate(transactionManager);
        this.logTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.mailEnabled = mailEnabled;
        this.mock = mock;
    }

    /**
     * 立即发送并记录。真实发送失败时只记录 failed、不抛错；邮件服务未配置时记录 failed 后抛错。
     *
     * @return 邮件记录状态
     */
    public String send(String to, String subject, String content, String bizType, Long bizId) {
        String cleanSubject = cleanSubject(subject);
        String status;
        String error = null;
        if (mailEnabled) {
            try {
                MailUtils.send(to, cleanSubject, content, false);
                status = STATUS_SENT;
            } catch (Exception e) {
                status = STATUS_FAILED;
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                log.warn("邮件发送失败 to={} biz={}:{}", to, bizType, bizId, e);
            }
        } else if (mock) {
            status = STATUS_MOCKED;
        } else {
            record(to, cleanSubject, content, bizType, bizId, STATUS_FAILED, "邮件服务未配置");
            throw new ServiceException("邮件服务未配置");
        }
        record(to, cleanSubject, content, bizType, bizId, status, error);
        return status;
    }

    /**
     * 当前事务提交后发送；没有事务时立即发送。失败只记录（failed 或日志），不影响调用方的业务事务。
     * 回调里重新进入注册时的租户上下文，保证邮件记录写到正确的租户
     */
    public void sendAfterCommit(String to, String subject, String content, String bizType, Long bizId) {
        String tenantId = TenantHelper.getTenantId();
        Runnable action = () -> {
            try {
                TenantHelper.dynamic(tenantId, () -> send(to, subject, content, bizType, bizId));
            } catch (Exception e) {
                log.warn("邮件发送异常 to={} biz={}:{}：{}", to, bizType, bizId, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    /**
     * 收件地址为空时没法发送：直接记一条失败记录
     */
    public void recordMissingAddress(String subject, String content, String bizType, Long bizId, String reason) {
        try {
            record("", cleanSubject(subject), content, bizType, bizId, STATUS_FAILED, reason);
        } catch (Exception e) {
            log.warn("写邮件记录失败：{}", e.getMessage());
        }
    }

    private void record(String to, String subject, String content, String bizType, Long bizId, String status, String error) {
        GsMailLog entry = new GsMailLog();
        entry.setToAddress(StringUtils.isBlank(to) ? "" : to);
        entry.setSubject(subject);
        entry.setContent(content);
        entry.setBizType(bizType);
        entry.setBizId(bizId);
        entry.setStatus(status);
        entry.setError(error == null ? null : StringUtils.substring(error, 0, MAX_ERROR));
        entry.setSendTime(new Date());
        logTx.executeWithoutResult(s -> mailLogMapper.insert(entry));
    }

    /** 主题不允许换行（防止邮件头注入），并限制长度 */
    static String cleanSubject(String subject) {
        String s = subject == null ? "" : subject.replaceAll("[\\r\\n]+", " ").trim();
        return s.length() > MAX_SUBJECT ? s.substring(0, MAX_SUBJECT) : s;
    }
}
