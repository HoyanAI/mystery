package org.dromara.gs.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.constant.TenantConstants;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.GsExamPaper;
import org.dromara.gs.exam.domain.GsExamPaperVersion;
import org.dromara.gs.exam.mapper.GsExamPaperMapper;
import org.dromara.gs.exam.mapper.GsExamPaperVersionMapper;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.springframework.stereotype.Component;

/**
 * 通识考试对实名认证的拦截：先通过考试才能提交实名。
 * 没有启用且已发布的试卷时放行；通过过一次就长期有效，换版不重考；已提交或已认证的老用户不受影响
 *
 * @author jin
 */
@RequiredArgsConstructor
@Component
public class GsGlobalExamGate {

    private final GsExamPaperMapper paperMapper;
    private final GsExamPaperVersionMapper versionMapper;

    /** 当前生效的通识试卷版本，没有时返回 null */
    public GsExamPaperVersion current() {
        return TenantHelper.dynamic(TenantConstants.DEFAULT_TENANT_ID, () -> {
            GsExamPaper p = paperMapper.selectOne(new LambdaQueryWrapper<GsExamPaper>()
                .eq(GsExamPaper::getScope, GsExamSpace.GLOBAL.code())
                .eq(GsExamPaper::getStatus, "0")
                .gt(GsExamPaper::getLatestVersionNo, 0), false);
            return p == null ? null : versionMapper.selectOne(new LambdaQueryWrapper<GsExamPaperVersion>()
                .eq(GsExamPaperVersion::getPaperId, p.getPaperId())
                .eq(GsExamPaperVersion::getVersionNo, p.getLatestVersionNo()), false);
        });
    }

    /** 此人的认证进度是否还需要通识考试（不看试卷是否存在） */
    public static boolean needed(GsVisitor visitor) {
        return visitor.getExamPassedTime() == null
            && (GsVisitorConstants.AUTH_REGISTERED.equals(visitor.getAuthStatus())
            || GsVisitorConstants.AUTH_REJECTED.equals(visitor.getAuthStatus()));
    }

    /** 是否还要先通过通识考试 */
    public boolean pending(GsVisitor visitor) {
        return needed(visitor) && current() != null;
    }

    public void requirePassed(GsVisitor visitor) {
        if (pending(visitor)) {
            throw new ServiceException("请先通过通识考试，再提交实名认证");
        }
    }
}
