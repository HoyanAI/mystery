package org.dromara.gs.appeal.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.appeal.domain.GsAppeal;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;

import java.util.Set;

/**
 * 申诉 Mapper。租户级表，租户条件由框架自动加
 *
 * @author jin
 */
public interface GsAppealMapper extends BaseMapperPlus<GsAppeal, GsAppeal> {

    /** 按可见工单筛选轮次，员工不限制门店。 */
    @Select("""
        <script>
        select r.round_id, r.round_name
        from gs_round r
        where exists (
          select 1 from gs_appeal a where a.round_id = r.round_id
          <if test="storeIds != null">
            and a.store_id in <foreach collection="storeIds" item="id" open="(" separator="," close=")">#{id}</foreach>
          </if>
        )
        <if test="namePattern != null">and r.round_name like #{namePattern}</if>
        order by r.round_id desc
        </script>
        """)
    IPage<GsRoundOptionVo> selectRoundOptions(IPage<GsRoundOptionVo> page, @Param("storeIds") Set<Long> storeIds, @Param("namePattern") String namePattern);
}
