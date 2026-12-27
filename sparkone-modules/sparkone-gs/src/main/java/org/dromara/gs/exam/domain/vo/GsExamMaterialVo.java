package org.dromara.gs.exam.domain.vo;

import lombok.Data;
import org.dromara.gs.exam.domain.GsExamMaterial;

/**
 * 培训材料
 *
 * @author jin
 */
@Data
public class GsExamMaterialVo {

    private Long materialId;
    private String title;
    /** 类型：pdf、video */
    private String kind;
    private String fileName;
    private Long fileSize;
    /** 分片大小与分片数，上传时用 */
    private Integer partSize;
    private Integer partCount;
    private String status;

    public static GsExamMaterialVo of(GsExamMaterial m) {
        GsExamMaterialVo vo = new GsExamMaterialVo();
        vo.setMaterialId(m.getMaterialId());
        vo.setTitle(m.getTitle());
        vo.setKind(m.getKind());
        vo.setFileName(m.getFileName());
        vo.setFileSize(m.getFileSize());
        vo.setPartSize(m.getPartSize());
        vo.setPartCount(m.getPartCount());
        vo.setStatus(m.getStatus());
        return vo;
    }
}
