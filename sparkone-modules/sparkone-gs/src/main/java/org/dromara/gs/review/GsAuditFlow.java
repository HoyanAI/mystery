package org.dromara.gs.review;

import cn.hutool.core.util.StrUtil;
import org.dromara.gs.config.domain.vo.GsAuditStep;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.task.GsTaskStatus;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/**
 * 审核流转（纯函数）：按轮次配置快照里的步骤列表算出第一步、下一步、是否 QC 步骤、对应任务状态、可退回去向。
 * <ul>
 * <li>第一步是列表里的第一项；通过后去向取步骤的 passTo，值为 {@code release} 表示放行。</li>
 * <li>passTo 为 release 的步骤是 QC 步骤，状态为 qc。其他步骤默认为 scoring，CK 补正重交时为 rescoring。</li>
 * <li>退回去向取步骤的 returnTo：{@code visitor} 表示退回访问员，其余是步骤标识。</li>
 * </ul>
 *
 * @author jin
 */
public final class GsAuditFlow {

    public static final String RELEASE = "release";
    public static final String VISITOR = "visitor";

    private GsAuditFlow() {
    }

    /** 默认两步：CK 评分、QC 终审 */
    public static List<GsAuditStep> defaultSteps() {
        List<GsAuditStep> steps = new ArrayList<>();
        steps.add(new GsAuditStep("ck", "CK 评分", "qc", new ArrayList<>(List.of(VISITOR))));
        steps.add(new GsAuditStep("qc", "QC 终审", RELEASE, new ArrayList<>(List.of(VISITOR, "ck"))));
        return steps;
    }

    /** 从配置快照 JSON 取 auditSteps；没有快照或缺项时用默认两步 */
    public static List<GsAuditStep> parseSteps(String snapshotJson) {
        if (StrUtil.isBlank(snapshotJson)) {
            return defaultSteps();
        }
        JsonNode node = QuestionnaireJson.read(snapshotJson).path("auditSteps");
        if (node.isString()) {
            // 兼容 auditSteps 以 JSON 文本存放
            node = QuestionnaireJson.read(node.stringValue());
        }
        if (node == null || !node.isArray() || node.isEmpty()) {
            return defaultSteps();
        }
        List<GsAuditStep> steps = new ArrayList<>();
        for (JsonNode s : node) {
            List<String> returnTo = new ArrayList<>();
            for (JsonNode r : s.path("returnTo")) {
                returnTo.add(r.asString());
            }
            steps.add(new GsAuditStep(s.path("key").asString(), s.path("name").asString(),
                s.path("passTo").asString(), returnTo));
        }
        return steps;
    }

    /** 第一步的标识 */
    public static String firstStep(List<GsAuditStep> steps) {
        return steps.get(0).getKey();
    }

    /** 按标识找步骤，找不到返回 null */
    public static GsAuditStep find(List<GsAuditStep> steps, String key) {
        for (GsAuditStep s : steps) {
            if (s.getKey().equals(key)) {
                return s;
            }
        }
        return null;
    }

    /** 是否第一步 */
    public static boolean isFirst(List<GsAuditStep> steps, String key) {
        return firstStep(steps).equals(key);
    }

    /** 通过后的去向：下一步的标识，或 {@link #RELEASE}；步骤不存在返回 null */
    public static String next(List<GsAuditStep> steps, String key) {
        GsAuditStep s = find(steps, key);
        return s == null ? null : s.getPassTo();
    }

    /** 通过该步骤即放行（该步骤是 QC 步骤） */
    public static boolean isQcStep(List<GsAuditStep> steps, String key) {
        return RELEASE.equals(next(steps, key));
    }

    /** 步骤的默认状态。补正重交时由交卷服务根据退回来源决定是否进入待重评。 */
    public static String taskStatus(List<GsAuditStep> steps, String key) {
        return isQcStep(steps, key) ? GsTaskStatus.QC : GsTaskStatus.SCORING;
    }

    /** 该步骤可退回的去向（visitor 或步骤标识），步骤不存在返回空 */
    public static List<String> returnTargets(List<GsAuditStep> steps, String key) {
        GsAuditStep s = find(steps, key);
        return s == null || s.getReturnTo() == null ? List.of() : List.copyOf(s.getReturnTo());
    }

    /** 去向的显示名：visitor 显示“访问员”，步骤显示步骤名，未知原样返回 */
    public static String targetName(List<GsAuditStep> steps, String target) {
        if (VISITOR.equals(target)) {
            return "访问员";
        }
        GsAuditStep s = find(steps, target);
        return s == null ? target : s.getName();
    }

    /** 默认 QC 抽样比例（百分比） */
    public static final int DEFAULT_SAMPLE_RATE = 20;

    /** 从配置快照取 QC 抽样比例（0 到 100），缺项用默认值 */
    public static int sampleRate(String snapshotJson) {
        if (StrUtil.isBlank(snapshotJson)) {
            return DEFAULT_SAMPLE_RATE;
        }
        JsonNode n = QuestionnaireJson.read(snapshotJson).path("qcSampleRate");
        return n.isNumber() ? Math.max(0, Math.min(100, n.asInt())) : DEFAULT_SAMPLE_RATE;
    }

    /**
     * QC 抽样：hash(taskId) % 100 &lt; rate。结果只取决于任务编号与比例，可复现；
     * 比例 100 全部抽中，0 全部不抽中
     */
    public static boolean sampled(long taskId, int rate) {
        long h = taskId * -7046029254386353131L;
        h ^= h >>> 32;
        return Math.floorMod((int) h, 100) < rate;
    }
}
