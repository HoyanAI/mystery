package org.dromara.gs.visitor.domain.vo;

import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.gs.visitor.domain.GsVisitor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 访问员本人看到的个人信息（访问员端 /gs/m/profile）
 *
 * @author jin
 */
@Data
@AutoMapper(target = GsVisitor.class)
public class GsVisitorProfileVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 访问员编号 */
    private Long visitorId;

    /** 手机号 */
    private String mobile;

    /** 邮箱 */
    private String email;

    /** 昵称 */
    private String nickName;

    /** 认证状态：registered 已注册、pending 待审核、verified 已认证、rejected 已驳回 */
    private String authStatus;

    /** 账号状态：0 正常，1 停用 */
    private String status;
}
