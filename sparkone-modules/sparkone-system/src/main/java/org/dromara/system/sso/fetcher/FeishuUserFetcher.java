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
 * 飞书通讯录拉取器（按 parent_department_id BFS 全树 + page_token 翻页）。
 *
 * @author SparkOne
 */
@Slf4j
@Service
public class FeishuUserFetcher implements PlatformUserFetcher {

    private static final String TOKEN_URL = "https://open.feishu.cn/open-apis/auth/v3/tenant_access_token/internal";
    private static final String DEPT_LIST_URL = "https://open.feishu.cn/open-apis/contact/v3/departments";
    private static final String USER_LIST_URL = "https://open.feishu.cn/open-apis/contact/v3/users";

    private static final String ROOT_DEPT_EXTERNAL_ID = "0";
    private static final int PAGE_SIZE = 50;
    private static final int MAX_DEPT_TRAVERSAL = 5_000;

    @Override
    public String platform() {
        return "feishu";
    }

    @Override
    public List<PlatformDept> fetchDepts(SysTenantSsoConfigVo cfg) {
        if (cfg == null || StrUtil.isBlank(cfg.getAppId()) || StrUtil.isBlank(cfg.getAppSecret())) {
            log.warn("[Feishu] appId/appSecret 未配置, tenantId={}", cfg == null ? null : cfg.getTenantId());
            return Collections.emptyList();
        }
        String token = fetchTenantAccessToken(cfg);
        if (StrUtil.isBlank(token)) {
            return Collections.emptyList();
        }
        Map<String, PlatformDept> byId = new LinkedHashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(ROOT_DEPT_EXTERNAL_ID);
        int visited = 0;
        while (!queue.isEmpty() && visited < MAX_DEPT_TRAVERSAL) {
            String parent = queue.pollFirst();
            visited++;
            for (JSONObject d : listChildDepts(token, parent)) {
                String id = d.getStr("department_id");
                if (StrUtil.isBlank(id) || byId.containsKey(id)) {
                    continue;
                }
                String parentId = d.getStr("parent_department_id");
                byId.put(id, new PlatformDept(
                    id,
                    ROOT_DEPT_EXTERNAL_ID.equals(parentId) ? null : parentId,
                    d.getStr("name"),
                    d.getInt("order", byId.size())));
                queue.add(id);
            }
        }
        if (visited >= MAX_DEPT_TRAVERSAL) {
            log.warn("[Feishu] 部门遍历达到上限 {}", MAX_DEPT_TRAVERSAL);
        }
        return new ArrayList<>(byId.values());
    }

    private List<JSONObject> listChildDepts(String token, String parentId) {
        List<JSONObject> out = new ArrayList<>();
        String pageToken = "";
        while (true) {
            String url = DEPT_LIST_URL + "?parent_department_id=" + parentId + "&page_size=" + PAGE_SIZE;
            if (StrUtil.isNotBlank(pageToken)) {
                url = url + "&page_token=" + pageToken;
            }
            String resp = HttpRequest.get(url)
                .header("Authorization", "Bearer " + token)
                .execute()
                .body();
            JSONObject json = JSONUtil.parseObj(resp);
            if (json.getInt("code", -1) != 0) {
                throw new IllegalStateException("飞书拉取部门失败 parent=" + parentId + ": " + json.getStr("msg"));
            }
            JSONObject data = json.getJSONObject("data");
            if (data == null) {
                return out;
            }
            JSONArray items = data.getJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.size(); i++) {
                    out.add(items.getJSONObject(i));
                }
            }
            if (!data.getBool("has_more", false)) {
                return out;
            }
            pageToken = data.getStr("page_token", "");
            if (StrUtil.isBlank(pageToken)) {
                return out;
            }
        }
    }

    @Override
    public List<PlatformUser> fetchUsers(SysTenantSsoConfigVo cfg) {
        if (cfg == null || StrUtil.isBlank(cfg.getAppId()) || StrUtil.isBlank(cfg.getAppSecret())) {
            log.warn("[Feishu] appId/appSecret 未配置, tenantId={}", cfg == null ? null : cfg.getTenantId());
            return Collections.emptyList();
        }
        String token = fetchTenantAccessToken(cfg);
        if (StrUtil.isBlank(token)) {
            return Collections.emptyList();
        }
        // 用 fetchDepts 拿到完整部门树后逐部门拉取用户，open_id 去重
        List<PlatformDept> depts = fetchDepts(cfg);
        Map<String, PlatformUser> seen = new LinkedHashMap<>();
        // 根部门下也可能直接挂用户
        collectUsersByDept(token, ROOT_DEPT_EXTERNAL_ID, seen);
        for (PlatformDept d : depts) {
            collectUsersByDept(token, d.externalId(), seen);
        }
        return new ArrayList<>(seen.values());
    }

    private void collectUsersByDept(String token, String deptId, Map<String, PlatformUser> seen) {
        String pageToken = "";
        while (true) {
            String url = USER_LIST_URL + "?department_id=" + deptId + "&page_size=" + PAGE_SIZE;
            if (StrUtil.isNotBlank(pageToken)) {
                url = url + "&page_token=" + pageToken;
            }
            String resp = HttpRequest.get(url)
                .header("Authorization", "Bearer " + token)
                .execute()
                .body();
            JSONObject json = JSONUtil.parseObj(resp);
            if (json.getInt("code", -1) != 0) {
                throw new IllegalStateException("飞书拉取用户失败 dept=" + deptId + ": " + json.getStr("msg"));
            }
            JSONObject data = json.getJSONObject("data");
            if (data == null) {
                return;
            }
            JSONArray items = data.getJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.size(); i++) {
                    JSONObject u = items.getJSONObject(i);
                    String openId = u.getStr("open_id");
                    if (StrUtil.isBlank(openId) || seen.containsKey(openId)) {
                        continue;
                    }
                    JSONArray deptIds = u.getJSONArray("department_ids");
                    String deptExternalId = deptIds != null && !deptIds.isEmpty()
                        ? deptIds.getStr(0)
                        : deptId;
                    JSONObject avatarObj = u.getJSONObject("avatar");
                    String avatar = avatarObj != null ? avatarObj.getStr("avatar_origin") : null;
                    seen.put(openId, new PlatformUser(
                        openId,
                        u.getStr("union_id"),
                        u.getStr("name"),
                        u.getStr("mobile"),
                        avatar,
                        deptExternalId));
                }
            }
            if (!data.getBool("has_more", false)) {
                return;
            }
            pageToken = data.getStr("page_token", "");
            if (StrUtil.isBlank(pageToken)) {
                return;
            }
        }
    }

    private String fetchTenantAccessToken(SysTenantSsoConfigVo cfg) {
        JSONObject body = JSONUtil.createObj()
            .set("app_id", cfg.getAppId())
            .set("app_secret", cfg.getAppSecret());
        String resp = HttpUtil.post(TOKEN_URL, body.toString());
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("code", -1) != 0) {
            log.error("[Feishu] 获取 tenant_access_token 失败: {}", resp);
            throw new IllegalStateException("飞书 tenant_access_token 获取失败: " + json.getStr("msg"));
        }
        return json.getStr("tenant_access_token");
    }
}
