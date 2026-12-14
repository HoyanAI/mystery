package org.dromara.gs.mail.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.mail.domain.GsMailLog;
import org.dromara.gs.mail.domain.bo.GsMailBo;
import org.dromara.gs.mail.domain.vo.GsMailVo;
import org.dromara.gs.mail.mapper.GsMailLogMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 邮件记录查询。gs_mail_log 是租户级表，不写租户条件；列表不返回正文
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsMailLogServiceImpl implements IGsMailLogService {

    private final GsMailLogMapper baseMapper;

    @Override
    public TableDataInfo<GsMailVo> selectPage(GsMailBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        LambdaQueryWrapper<GsMailLog> lqw = new LambdaQueryWrapper<GsMailLog>()
            .select(GsMailLog::getMailId, GsMailLog::getToAddress, GsMailLog::getSubject, GsMailLog::getBizType,
                GsMailLog::getBizId, GsMailLog::getStatus, GsMailLog::getError, GsMailLog::getSendTime)
            .like(StrUtil.isNotBlank(bo.getToAddress()), GsMailLog::getToAddress, bo.getToAddress())
            .eq(StrUtil.isNotBlank(bo.getBizType()), GsMailLog::getBizType, bo.getBizType())
            .eq(bo.getBizId() != null, GsMailLog::getBizId, bo.getBizId())
            .eq(StrUtil.isNotBlank(bo.getStatus()), GsMailLog::getStatus, bo.getStatus())
            .orderByDesc(GsMailLog::getMailId);
        Page<GsMailLog> page = baseMapper.selectPage(pageQuery.build(), lqw);
        List<GsMailVo> rows = new ArrayList<>(page.getRecords().size());
        for (GsMailLog m : page.getRecords()) {
            GsMailVo vo = new GsMailVo();
            vo.setMailId(m.getMailId());
            vo.setToAddress(m.getToAddress());
            vo.setSubject(m.getSubject());
            vo.setBizType(m.getBizType());
            vo.setBizId(m.getBizId());
            vo.setStatus(m.getStatus());
            vo.setError(m.getError());
            vo.setSendTime(m.getSendTime());
            rows.add(vo);
        }
        TableDataInfo<GsMailVo> info = TableDataInfo.build(rows);
        info.setTotal(page.getTotal());
        return info;
    }
}
