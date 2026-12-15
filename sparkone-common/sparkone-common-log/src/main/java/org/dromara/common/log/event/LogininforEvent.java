package org.dromara.common.log.event;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import org.dromara.common.core.utils.ServletUtils;
import org.dromara.common.satoken.utils.LoginHelper;

import java.io.Serial;
import java.io.Serializable;

/**
 * 登录事件
 *
 * @author Lion Li
 */

@Data
public class LogininforEvent implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 租户ID
     */
    private String tenantId;

    /**
     * 用户账号
     */
    private String username;

    /**
     * 登录状态 0成功 1失败
     */
    private String status;

    /**
     * 提示消息
     */
    private String message;

    private String ip;
    private String userAgent;
    private String clientId;

    /**
     * 在发布事件前保存登录日志需要的字段，异步监听时容器可能已回收请求。
     */
    public void setRequest(HttpServletRequest request) {
        if (request != null) {
            ip = ServletUtils.getClientIP(request);
            userAgent = request.getHeader("User-Agent");
            clientId = request.getHeader(LoginHelper.CLIENT_KEY);
        }
    }

    /**
     * 其他参数
     */
    private Object[] args;

}
