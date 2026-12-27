package org.dromara.gs.round.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.exam.domain.vo.GsExamOptionVo;
import org.dromara.gs.round.domain.bo.GsRoundBo;
import org.dromara.gs.round.domain.bo.GsRoundStoresBo;
import org.dromara.gs.round.domain.vo.GsRoundImportVo;
import org.dromara.gs.round.domain.vo.GsRoundPublishVo;
import org.dromara.gs.round.domain.vo.GsRoundStoreVo;
import org.dromara.gs.round.domain.vo.GsRoundVo;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.domain.vo.GsStoreVo;

import java.io.InputStream;
import java.util.Collection;
import java.util.List;

/**
 * 轮次服务
 *
 * @author jin
 */
public interface IGsRoundService {

    /** 轮次分页列表 */
    TableDataInfo<GsRoundVo> selectPage(GsRoundBo bo, PageQuery pageQuery);

    /** 轮次详情 */
    GsRoundVo selectById(Long roundId);

    /** 新建草稿轮次，返回轮次编号 */
    Long insert(GsRoundBo bo);

    /** 修改轮次，仅草稿 */
    void update(GsRoundBo bo);

    /** 删除轮次，仅草稿 */
    void delete(Long roundId);

    /** 当轮名单 */
    List<GsRoundStoreVo> listStores(Long roundId);

    /** 启用且尚未加入当轮的候选门店。全选时整批返回或提示超限。 */
    TableDataInfo<GsStoreVo> listStoreCandidates(Long roundId, GsStoreBo filters, PageQuery pageQuery, boolean all);

    /** 手工加入名单；执行中的轮次同时生成任务 */
    void addStores(Long roundId, GsRoundStoresBo bo);

    /** 草稿名单内原地更新基准价。 */
    void updateStorePrices(Long roundId, GsRoundStoresBo bo);

    /** 从名单删除，仅草稿 */
    void deleteStores(Long roundId, Collection<Long> ids);

    /**
     * 导入名单，仅草稿。有任何错误行整批不写入并抛业务异常
     *
     * @param mode replace 覆盖或 append 追加
     */
    GsRoundImportVo importStores(Long roundId, InputStream input, String mode);

    /** 发布 */
    GsRoundPublishVo publish(Long roundId);

    /** 执行中 到 收尾中 */
    void closing(Long roundId);

    /** 收尾中 到 已完结 */
    void finish(Long roundId);

    /**
     * 更换已发布轮次的考试试卷版本。已通过的人不受影响，考到一半的按开考时的版本判分
     *
     * @param examVersionId 新版本，空表示取消考试，改由前台手工标记
     */
    void changeExam(Long roundId, Long examVersionId);

    /** 项目下可选的试卷版本 */
    List<GsExamOptionVo> examOptions(Long projectId);
}
