package org.dromara.gs.invitation;

import java.util.List;

/**
 * 邀请状态
 *
 * @author jin
 */
public interface GsInvitationStatus {
    /** 已发出 */
    String SENT = "sent";
    /** 已接受 */
    String ACCEPTED = "accepted";
    /** 已拒绝 */
    String REJECTED = "rejected";
    /** 已过期 */
    String EXPIRED = "expired";
    /** 已撤销 */
    String REVOKED = "revoked";
    /** 已选中 */
    String SELECTED = "selected";
    /** 未选中 */
    String UNSELECTED = "unselected";

    /** 有效邀请：与库里部分唯一索引的条件一致 */
    List<String> ACTIVE = List.of(SENT, ACCEPTED, SELECTED);
    /** 尚未确定承接人的有效邀请：前台可以撤销，选中承接人时其余的变为未选中 */
    List<String> OPEN = List.of(SENT, ACCEPTED);
}
