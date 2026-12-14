package org.dromara.gs.mail.service;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.time.LocalDate;

/**
 * 邮件正文模板。全部是纯文本，各字段按原样拼接，不做 HTML 处理（邮件以纯文本发送，不会被当作 HTML 解析）
 *
 * @author jin
 */
public final class GsMailTemplates {

    private GsMailTemplates() {
    }

    /** 邮件里引用的任务信息 */
    public record Info(String brand, String storeName, String address, BigDecimal price, String roundName,
                       LocalDate startDate, LocalDate endDate) {
    }

    public static String invitationSubject(Info i) {
        return "【" + s(i.brand()) + "】神秘访客邀请：" + s(i.storeName());
    }

    public static String invitationBody(Info i, Date expireTime) {
        return "您好，" + s(i.brand()) + " 邀请您执行一次神秘访客任务。\n\n"
            + taskLines(i)
            + "邀请有效期至：" + fmt(expireTime) + "\n\n"
            + "请登录访问员端，在“邀请”页面接受或拒绝。";
    }

    public static String unselectedSubject(Info i) {
        return "【" + s(i.brand()) + "】邀请结果通知：" + s(i.storeName());
    }

    public static String unselectedBody(Info i) {
        return "您好，您受邀的任务“" + s(i.storeName()) + "”已确定由其他访问员承接，本次邀请未被选中。感谢您的响应。\n\n"
            + taskLines(i);
    }

    public static String cancelSubject(Info i) {
        return "【" + s(i.brand()) + "】任务已取消：" + s(i.storeName());
    }

    public static String cancelBody(Info i, String reason) {
        return "您好，您承接的任务“" + s(i.storeName()) + "”已被取消。\n原因：" + s(reason) + "\n\n" + taskLines(i);
    }

    public static String withdrawSubject(Info i) {
        return "【" + s(i.brand()) + "】任务已撤回：" + s(i.storeName());
    }

    public static String withdrawBody(Info i, String reason) {
        return "您好，您承接的任务“" + s(i.storeName()) + "”已被撤回，任务回到待分配。\n原因：" + s(reason) + "\n\n" + taskLines(i);
    }

    public static String returnSubject(Info i) {
        return "【" + s(i.brand()) + "】任务需要补正：" + s(i.storeName());
    }

    public static String returnBody(Info i, String reason) {
        return "您好，您提交的任务“" + s(i.storeName()) + "”经审核需要补正，请登录访问员端修改后重新提交。\n退回原因：" + s(reason)
            + "\n\n" + taskLines(i);
    }

    public static String reminderSubject(Info i) {
        return "【" + s(i.brand()) + "】任务提醒：" + s(i.storeName());
    }

    public static String reminderBody(Info i, String kind, int amount) {
        String when = "hours".equals(kind) ? amount + " 小时" : amount + " 天";
        return "您好，您承接的任务“" + s(i.storeName()) + "”已开放超过 " + when + "，请尽快完成。\n\n" + taskLines(i);
    }

    private static String taskLines(Info i) {
        StringBuilder sb = new StringBuilder();
        sb.append("品牌：").append(s(i.brand())).append('\n');
        sb.append("门店：").append(s(i.storeName())).append('\n');
        sb.append("地址：").append(s(i.address())).append('\n');
        sb.append("单价：").append(i.price() == null ? "" : i.price().toPlainString()).append(" 元\n");
        sb.append("轮次：").append(s(i.roundName())).append('\n');
        sb.append("执行时间：").append(fmtDay(i.startDate())).append(" 至 ").append(fmtDay(i.endDate())).append('\n');
        return sb.toString();
    }

    private static String s(String v) {
        return v == null ? "" : v;
    }

    private static String fmt(Date d) {
        return d == null ? "" : new SimpleDateFormat("yyyy-MM-dd HH:mm").format(d);
    }

    private static String fmtDay(LocalDate d) {
        return d == null ? "" : d.toString();
    }
}
