package org.dromara.gs.visitor.domain.bo;

import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.mybatis.core.domain.BaseEntity;
import org.dromara.gs.visitor.domain.GsVisitor;

/**
 * 访问员查询条件（后台列表）
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@AutoMapper(target = GsVisitor.class, reverseConvertGenerate = false)
public class GsVisitorBo extends BaseEntity {

    /** 手机号 */
    private String mobile;

    /** 真实姓名 */
    private String realName;

    /** 城市 */
    private String city;

    /** 认证状态 */
    private String authStatus;

    /** 账号状态 */
    private String status;
}
