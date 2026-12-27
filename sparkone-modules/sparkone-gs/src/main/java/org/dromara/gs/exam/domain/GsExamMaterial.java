package org.dromara.gs.exam.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

/**
 * 考试培训材料（PDF 或视频）。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_exam_material")
public class GsExamMaterial extends TenantEntity {

    /** 材料编号 */
    @TableId(value = "material_id")
    private Long materialId;

    /** 试卷编号 */
    private Long paperId;

    /** 标题 */
    private String title;

    /** 类型：pdf、video */
    private String kind;

    /** 原文件名，只用于展示 */
    private String fileName;

    /** 内容类型 */
    private String contentType;

    /** 文件大小（字节） */
    private Long fileSize;

    /** 分片大小 */
    private Integer partSize;

    /** 分片数 */
    private Integer partCount;

    /** 对象键 */
    private String objectKey;

    /** 分片上传编号 */
    private String uploadId;

    /** 存储：s3、local */
    private String store;

    /** 状态：uploading、saved、invalid */
    private String status;
}
