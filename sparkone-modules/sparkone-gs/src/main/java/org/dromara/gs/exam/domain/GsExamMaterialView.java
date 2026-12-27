package org.dromara.gs.exam.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 培训材料打开记录。交叉数据。材料内容不可改，所以打开过一次就一直有效，重考不用再看
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_exam_material_view")
public class GsExamMaterialView extends TenantEntity {

    @TableId(value = "id")
    private Long id;
    private Long visitorId;
    private Long materialId;
    /** 首次打开时间 */
    private Date viewTime;
}
