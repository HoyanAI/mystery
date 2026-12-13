package org.dromara.system.sso.fetcher;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.sso.dto.PlatformDept;
import org.dromara.system.sso.dto.PlatformUser;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 钉钉通讯录拉取器（递归遍历部门树 + 分页拉用户）。
 *
 * @author SparkOne
 */
@Slf4j
@Service
public class DingTalkUserFetcher implements PlatformUserFetcher {

    private static final String GET_TOKEN_URL = "https://oapi.dingtalk.com/gettoken";
    private static final String LIST_SUB_DEPT_URL = "https://oapi.dingtalk.com/topapi/v2/department/listsub";
    private static final String LIST_USER_URL = "https://oapi.dingtalk.com/topapi/v2/user/list";

    private static final long ROOT_DEPT_ID = 1L;
    private static final int USER_PAGE_SIZE = 100;
    private static final int MAX_DEPT_TRAVERSAL = 5_000;

    @Override
    public String platform() {
        return "dingtalk";
    }

    @Override
    public List<PlatformDept> fetchDepts(SysTenantSsoConfigVo cfg) {
        if (cfg == null || StrUtil.isBlank(cfg.getAppId()) || StrUtil.isBlank(cfg.getAppSecret())) {
            log.warn("[DingTalk] appId/appSecret 未配置, tenantId={}", cfg == null ? null : cfg.getTenantId());
            return Collections.emptyList();
        }
        String token = fetchAccessToken(cfg);
        if (StrUtil.isBlank(token)) {
            return Collections.emptyList();
        }
        // BFS 遍历整棵部门树
        Map<String, PlatformDept> byId = new LinkedHashMap<>();
        byId.put(String.valueOf(ROOT_DEPT_ID),
            new PlatformDept(String.valueOf(ROOT_DEPT_ID), null, "根部门", 0));
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(ROOT_DEPT_ID);
        int visited = 0;
        while (!queue.isEmpty() && visited < MAX_DEPT_TRAVERSAL) {
            Long deptId = queue.pollFirst();
            visited++;
            JSONArray subs = listSubDepts(token, deptId);
            for (int i = 0; i < subs.size(); i++) {
                JSONObject d = subs.getJSONObject(i);
                long id = d.getLong("dept_id");
                long parent = d.getLong("parent_id", deptId);
                String key = String.valueOf(id);
                if (byId.containsKey(key)) {
                    continue;
                }
                byId.put(key, new PlatformDept(
                    key,
                    String.valueOf(parent),
                    d.getStr("name"),
                    d.getInt("order", 0) == 0 ? byId.size() : d.getInt("order")));
                queue.add(id);
            }
        }
        if (visited >= MAX_DEPT_TRAVERSAL) {
            log.warn("[DingTalk] 部门遍历达到上限 {}，可能存在环或超大组织", MAX_DEPT_TRAVERSAL);
        }
        return new ArrayList<>(byId.values());
    }

    private JSONArray listSubDepts(String token, long parentDeptId) {
        String url = LIST_SUB_DEPT_URL + "?access_token=" + token;
        JSONObject body = JSONUtil.createObj().set("dept_id", parentDeptId);
        String resp = HttpRequest.post(url).body(body.toString()).execute().body();
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            throw new IllegalStateException("钉钉拉取部门失败 dept=" + parentDeptId + ": " + json.getStr("errmsg"));
        }
        JSONArray arr = json.getJSONArray("result");
        return arr == null ? new JSONArray() : arr;
    }

    @Override
    public List<PlatformUser> fetchUsers(SysTenantSsoConfigVo cfg) {
        if (cfg == null || StrUtil.isBlank(cfg.getAppId()) || StrUtil.isBlank(cfg.getAppSecret())) {
            log.warn("[DingTalk] appId/appSecret 未配置, tenantId={}", cfg == null ? null : cfg.getTenantId());
            return Collections.emptyList();
        }
        String token = fetchAccessToken(cfg);
        if (StrUtil.isBlank(token)) {
            return Collections.emptyList();
        }
        // 收集所有部门 ID 后分别分页拉取用户。同一用户可能出现在多部门，按 userid 去重，归属保留首次出现的部门。
        List<PlatformDept> depts = fetchDepts(cfg);
        Map<String, PlatformUser> seen = new LinkedHashMap<>();
        for (PlatformDept d : depts) {
            long deptId;
            try {
                deptId = Long.parseLong(d.externalId());
            } catch (NumberFormatException e) {
                continue;
            }
            collectUsersByDept(token, deptId, seen);
        }
        return new ArrayList<>(seen.values());
    }

    private void collectUsersByDept(String token, long deptId, Map<String, PlatformUser> seen) {
        long cursor = 0L;
        while (true) {
            String url = LIST_USER_URL + "?access_token=" + token;
            JSONObject body = JSONUtil.createObj()
                .set("dept_id", deptId)
                .set("cursor", cursor)
                .set("size", USER_PAGE_SIZE);
            String resp = HttpRequest.post(url).body(body.toString()).execute().body();
            JSONObject json = JSONUtil.parseObj(resp);
            if (json.getInt("errcode", -1) != 0) {
                throw new IllegalStateException("钉钉拉取用户失败 dept=" + deptId + ": " + json.getStr("errmsg"));
            }
            JSONObject result = json.getJSONObject("result");
            if (result == null) {
                return;
            }
            JSONArray list = result.getJSONArray("list");
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    JSONObject u = list.getJSONObject(i);
                    String userid = u.getStr("userid");
                    if (StrUtil.isBlank(userid) || seen.containsKey(userid)) {
                        continue;
                    }
                    JSONArray deptIds = u.getJSONArray("dept_id_list");
                    String deptExternalId = deptIds != null && !deptIds.isEmpty()
                        ? String.valueOf(deptIds.getLong(0))
                        : String.valueOf(deptId);
                    seen.put(userid, new PlatformUser(
                        userid,
                        u.getStr("unionid"),
                        u.getStr("name"),
                        u.getStr("mobile"),
                        u.getStr("avatar"),
                        deptExternalId));
                }
            }
            if (!result.getBool("has_more", false)) {
                return;
            }
            cursor = result.getLong("next_cursor", 0L);
            if (cursor <= 0) {
                return;
            }
        }
    }

    private String fetchAccessToken(SysTenantSsoConfigVo cfg) {
        String url = GET_TOKEN_URL + "?appkey=" + cfg.getAppId() + "&appsecret=" + cfg.getAppSecret();
        String resp = HttpUtil.get(url);
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            log.error("[DingTalk] 获取 access_token 失败: {}", resp);
            throw new IllegalStateException("钉钉 access_token 获取失败: " + json.getStr("errmsg"));
        }
        return json.getStr("access_token");
    }
}
