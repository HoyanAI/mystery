package org.dromara.gs.answer.domain.bo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量保存作答
 *
 * @author jin
 */
@Data
public class GsAnswerSaveBo {

    /** 访问员打开页面时取得的问卷版本 */
    private Long versionId;

    /** 作答项，一次最多 500 项 */
    @NotNull(message = "作答不能为空")
    @Size(max = 500, message = "一次最多保存{max}项")
    @Valid
    private List<GsAnswerItemBo> items;

    /** 续填回到的模块标识，可空（不传不改） */
    @Size(max = 64, message = "模块标识过长")
    private String currentModule;
}
