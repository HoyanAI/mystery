package org.dromara.gs.config.domain.vo;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 审核步骤。key 在配置内唯一；passTo 是下一步的 key 或 release（放行）；
 * returnTo 是可退回的去向：visitor（访问员）或已存在的步骤 key
 *
 * @author jin
 */
@Data
public class GsAuditStep implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 步骤标识 */
    @NotBlank(message = "步骤标识不能为空")
    private String key;

    /** 步骤名称 */
    @NotBlank(message = "步骤名称不能为空")
    private String name;

    /** 通过后去向 */
    @NotBlank(message = "通过去向不能为空")
    private String passTo;

    /** 可退回的去向 */
    private List<String> returnTo = new ArrayList<>();

    public GsAuditStep() {
    }

    public GsAuditStep(String key, String name, String passTo, List<String> returnTo) {
        this.key = key;
        this.name = name;
        this.passTo = passTo;
        this.returnTo = returnTo;
    }
}
