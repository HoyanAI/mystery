package org.dromara.system.sso.fetcher;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.sso.dto.PlatformDept;
import org.dromara.system.sso.dto.PlatformUser;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 企业微信通讯录拉取器：
 * <ul>
 *   <li>/department/list 拿全部可见部门</li>
 *   <li>对每个可见部门调 /user/list?fetch_child=0 拿成员，按 userid 去重</li>
 * </ul>
 *
 * <p>不再使用 /user/list_id（要求"通讯录同步 secret"，自建应用 secret 会 48002）
 * 与 /user/get（"通讯录同步 secret"调用会 48009）。</p>
 *
 * <p>注意：新建自建应用调用 /user/list 不再返回 mobile/email/avatar 等敏感字段，
 * 系统设计已不依赖 mobile，匹配主键以 userid 为准。</p>
 *
 * @author SparkOne
 */
@Slf4j
@Service
public class WeComUserFetcher implements PlatformUserFetcher {

    private static final String GET_TOKEN_URL = "https://qyapi.weixin.qq.com/cgi-bin/gettoken";
    private static final String DEPT_LIST_URL = "https://qyapi.weixin.qq.com/cgi-bin/department/list";
    private static final String USER_LIST_URL = "https://qyapi.weixin.qq.com/cgi-bin/user/list";

    private static final long ROOT_DEPT_ID = 1L;

    @Override
    public String platform() {
        return "wecom";
    }

    @Override
    public List<PlatformDept> fetchDepts(SysTenantSsoConfigVo cfg) {
        if (cfg == null || StrUtil.isBlank(cfg.getCorpId()) || StrUtil.isBlank(cfg.getAppSecret())) {
            log.warn("[WeCom] corpId/appSecret 未配置, tenantId={}", cfg == null ? null : cfg.getTenantId());
            return Collections.emptyList();
        }
        String token = fetchAccessToken(cfg);
        if (StrUtil.isBlank(token)) {
            return Collections.emptyList();
        }
        String resp = HttpUtil.get(DEPT_LIST_URL + "?access_token=" + token);
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            throw new IllegalStateException("企业微信拉取部门失败: " + json.getStr("errmsg"));
        }
        JSONArray department = json.getJSONArray("department");
        List<PlatformDept> depts = new ArrayList<>();
        if (department == null) {
            return depts;
        }
        for (int i = 0; i < department.size(); i++) {
            JSONObject d = department.getJSONObject(i);
            long id = d.getLong("id");
            Long parent = d.getLong("parentid");
            depts.add(new PlatformDept(
                String.valueOf(id),
                parent == null || parent == 0L ? null : String.valueOf(parent),
                d.getStr("name"),
                d.getInt("order", i)));
        }
        return depts;
    }

    @Override
    public List<PlatformUser> fetchUsers(SysTenantSsoConfigVo cfg) {
        if (cfg == null || StrUtil.isBlank(cfg.getCorpId()) || StrUtil.isBlank(cfg.getAppSecret())) {
            log.warn("[WeCom] corpId/appSecret 未配置, tenantId={}", cfg == null ? null : cfg.getTenantId());
            return Collections.emptyList();
        }
        String token = fetchAccessToken(cfg);
        if (StrUtil.isBlank(token)) {
            return Collections.emptyList();
        }
        List<Long> deptIds = fetchVisibleDeptIds(token);
        if (deptIds.isEmpty()) {
            // 通常是应用「可见范围」未勾选任何部门所致 → 视为失败，落 FAILED 状态
            throw new IllegalStateException(
                "企业微信应用可见部门列表为空，请在企微后台为该应用配置「可见范围」");
        }

        Map<String, PlatformUser> seen = new LinkedHashMap<>();
        int failedDepts = 0;
        for (Long deptId : deptIds) {
            try {
                List<PlatformUser> users = fetchDeptUsers(token, deptId);
                for (PlatformUser u : users) {
                    seen.putIfAbsent(u.externalId(), u);
                }
            } catch (Exception ex) {
                failedDepts++;
                log.warn("[WeCom] /user/list 失败 deptId={}: {}", deptId, ex.getMessage());
            }
        }

        if (seen.isEmpty() && failedDepts > 0) {
            // 全部部门拉取均失败 → 抛出让上层标记 FAILED，避免再次"成功 0 条"
            throw new IllegalStateException(
                "企业微信所有部门成员拉取均失败，failedDepts=" + failedDepts + " / " + deptIds.size());
        }
        return new ArrayList<>(seen.values());
    }

    /**
     * 单个部门成员（fetch_child=0），返回完整成员字段；新建应用 mobile/avatar 字段可能缺失。
     */
    private List<PlatformUser> fetchDeptUsers(String token, long deptId) {
        String url = USER_LIST_URL + "?access_token=" + token
            + "&department_id=" + deptId + "&fetch_child=0";
        String resp = HttpUtil.get(url);
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            throw new IllegalStateException("企业微信拉取部门成员失败 deptId=" + deptId
                + ": " + json.getStr("errmsg"));
        }
        JSONArray arr = json.getJSONArray("userlist");
        if (arr == null || arr.isEmpty()) {
            return Collections.emptyList();
        }
        List<PlatformUser> list = new ArrayList<>(arr.size());
        for (int i = 0; i < arr.size(); i++) {
            JSONObject u = arr.getJSONObject(i);
            String userid = u.getStr("userid");
            if (StrUtil.isBlank(userid)) {
                continue;
            }
            JSONArray udepts = u.getJSONArray("department");
            String deptExternalId = udepts != null && !udepts.isEmpty()
                ? String.valueOf(udepts.getLong(0))
                : String.valueOf(ROOT_DEPT_ID);
            list.add(new PlatformUser(
                userid,
                u.getStr("open_userid"),
                u.getStr("name"),
                u.getStr("mobile"),
                u.getStr("avatar"),
                deptExternalId));
        }
        return list;
    }

    /**
     * 复用 /department/list 仅取 id 字段，避免与 fetchDepts 重复构造 PlatformDept。
     */
    private List<Long> fetchVisibleDeptIds(String token) {
        String resp = HttpUtil.get(DEPT_LIST_URL + "?access_token=" + token);
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            throw new IllegalStateException("企业微信 /department/list 失败: " + json.getStr("errmsg"));
        }
        JSONArray departments = json.getJSONArray("department");
        if (departments == null || departments.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> ids = new ArrayList<>(departments.size());
        for (int i = 0; i < departments.size(); i++) {
            ids.add(departments.getJSONObject(i).getLong("id"));
        }
        return ids;
    }

    private String fetchAccessToken(SysTenantSsoConfigVo cfg) {
        String url = GET_TOKEN_URL + "?corpid=" + cfg.getCorpId() + "&corpsecret=" + cfg.getAppSecret();
        String resp = HttpUtil.get(url);
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            log.error("[WeCom] 获取 access_token 失败: {}", resp);
            throw new IllegalStateException("企业微信 access_token 获取失败: " + json.getStr("errmsg"));
        }
        return json.getStr("access_token");
    }
}
