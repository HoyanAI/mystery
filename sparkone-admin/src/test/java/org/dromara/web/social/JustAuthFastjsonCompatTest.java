package org.dromara.web.social;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.JSONPath;
import com.sun.net.httpserver.HttpServer;
import me.zhyd.oauth.config.AuthConfig;
import me.zhyd.oauth.config.AuthSource;
import me.zhyd.oauth.exception.AuthException;
import me.zhyd.oauth.model.AuthCallback;
import me.zhyd.oauth.model.AuthToken;
import me.zhyd.oauth.model.AuthUser;
import me.zhyd.oauth.request.AbstractAuthWeChatEnterpriseRequest;
import me.zhyd.oauth.request.AuthDefaultRequest;
import me.zhyd.oauth.request.AuthGiteeRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T2.7 PoC：JustAuth 1.16.7 依赖 fastjson（com.alibaba.fastjson.*）。
 * 本测试驱动 JustAuth 真实请求类的 JSON 解析路径（企微扫码 V2、Gitee），并直接覆盖
 * JustAuth 字节码里用到的全部 fastjson API，用于验证 fastjson 2.0.x 兼容包是否可替换 1.2.83。
 * 不依赖 Spring 上下文与外网：企微请求通过自定义 AuthSource 指向本地 HttpServer。
 */
@Tag("dev")
@Tag("prod")
class JustAuthFastjsonCompatTest {

    private static HttpServer server;
    private static String base;
    /** path -> 响应体 */
    private static final Map<String, String> RESP = new ConcurrentHashMap<>();

    @BeforeAll
    static void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            String body = RESP.getOrDefault(ex.getRequestURI().getPath(), "{\"errcode\":404,\"errmsg\":\"nf\"}");
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    // ------------------------------------------------------------------ 企微扫码 V2 (真实请求类 + 本地 HTTP)

    private enum LocalWeCom implements AuthSource {
        INSTANCE;

        @Override
        public String authorize() {
            return base + "/wwopen/sso/qrConnect";
        }

        @Override
        public String accessToken() {
            return base + "/cgi-bin/gettoken";
        }

        @Override
        public String userInfo() {
            return base + "/cgi-bin/user/getuserinfo";
        }

        @Override
        public Class<? extends AuthDefaultRequest> getTargetClass() {
            return LocalWeComRequest.class;
        }
    }

    static class LocalWeComRequest extends AbstractAuthWeChatEnterpriseRequest {
        LocalWeComRequest() {
            super(AuthConfig.builder().clientId("wwcorp").clientSecret("sec").redirectUri("http://localhost/cb")
                .agentId("1000002").build(), LocalWeCom.INSTANCE);
        }
    }

    @Test
    void wecomAccessTokenParsedFromRealRequestClass() {
        RESP.put("/cgi-bin/gettoken", "{\"errcode\":0,\"errmsg\":\"ok\",\"access_token\":\"accesstoken000001\",\"expires_in\":7200}");
        AuthCallback cb = new AuthCallback();
        cb.setCode("CODE1");
        AuthToken token = new LocalWeComRequest().getAccessToken(cb);
        assertEquals("accesstoken000001", token.getAccessToken());
        assertEquals(7200, token.getExpireIn());
        assertEquals("CODE1", token.getCode());
    }

    @Test
    void wecomAccessTokenErrcodeThrows() {
        RESP.put("/cgi-bin/gettoken", "{\"errcode\":40013,\"errmsg\":\"invalid corpid\"}");
        AuthCallback cb = new AuthCallback();
        cb.setCode("CODE1");
        AuthException e = assertThrows(AuthException.class, () -> new LocalWeComRequest().getAccessToken(cb));
        assertTrue(e.getMessage().contains("invalid corpid"), e.getMessage());
    }

    @Test
    void wecomUserInfoNonMemberAndError() {
        LocalWeComRequest req = new LocalWeComRequest();
        AuthToken token = AuthToken.builder().accessToken("t").code("c").build();
        // 非企业成员：只有 OpenId、没有 UserId
        RESP.put("/cgi-bin/user/getuserinfo", "{\"errcode\":0,\"errmsg\":\"ok\",\"OpenId\":\"OPENID\",\"DeviceId\":\"DEVICEID\"}");
        assertThrows(AuthException.class, () -> req.getUserInfo(token));
        // 错误码
        RESP.put("/cgi-bin/user/getuserinfo", "{\"errcode\":40029,\"errmsg\":\"invalid code\"}");
        AuthException e = assertThrows(AuthException.class, () -> req.getUserInfo(token));
        assertTrue(e.getMessage().contains("invalid code"), e.getMessage());
    }

    // ------------------------------------------------------------------ Gitee (覆盖 doPost/doGet，走真实 getAccessToken/getUserInfo 解析)

    static class StubGitee extends AuthGiteeRequest {
        String tokenBody;
        String userBody;

        StubGitee() {
            super(AuthConfig.builder().clientId("id").clientSecret("sec").redirectUri("http://localhost/cb").build());
        }

        @Override
        protected String doPostAuthorizationCode(String code) {
            return tokenBody;
        }

        @Override
        protected String doGetUserInfo(AuthToken authToken) {
            return userBody;
        }
    }

    @Test
    void giteeTokenAndUserInfo() {
        StubGitee g = new StubGitee();
        g.tokenBody = "{\"access_token\":\"gt\",\"token_type\":\"bearer\",\"expires_in\":86400,\"refresh_token\":\"rt\","
            + "\"scope\":\"user_info\",\"created_at\":1700000000}";
        AuthCallback cb = new AuthCallback();
        cb.setCode("c");
        AuthToken t = g.getAccessToken(cb);
        assertEquals("gt", t.getAccessToken());
        assertEquals("rt", t.getRefreshToken());
        assertEquals(86400, t.getExpireIn());
        assertEquals("user_info", t.getScope());

        g.userBody = "{\"id\":12345,\"login\":\"octo\",\"name\":\"Octo Cat\",\"avatar_url\":\"https://x/a.png\","
            + "\"blog\":\"https://blog\",\"company\":\"ACME\",\"email\":\"o@x.com\",\"bio\":\"hi\"}";
        AuthUser u = g.getUserInfo(t);
        assertEquals("12345", u.getUuid());
        assertEquals("octo", u.getUsername());
        assertEquals("Octo Cat", u.getNickname());
        assertEquals("o@x.com", u.getEmail());
        // rawUserInfo 为 fastjson JSONObject；Map 视图可读
        Map<String, ?> raw = u.getRawUserInfo();
        assertEquals("ACME", raw.get("company"));
    }

    @Test
    void giteeErrorResponse() {
        StubGitee g = new StubGitee();
        g.tokenBody = "{\"error\":\"invalid_grant\",\"error_description\":\"bad code\"}";
        AuthCallback cb = new AuthCallback();
        cb.setCode("c");
        assertThrows(AuthException.class, () -> g.getAccessToken(cb));
    }

    // ------------------------------------------------------------------ JustAuth 字节码使用的 fastjson API 全覆盖

    @Test
    void fastjsonApiSurfaceUsedByJustAuth() {
        String json = "{\"code\":0,\"ok\":true,\"big\":9007199254740993,\"s\":\"v\",\"nul\":null,"
            + "\"data\":{\"user\":{\"name\":\"n\",\"id\":7}},"
            + "\"list\":[{\"k\":\"a\"},{\"k\":\"b\"}],\"empty\":[]}";
        JSONObject o = JSON.parseObject(json);
        assertSame(JSONObject.class, o.getClass());
        assertEquals("v", o.getString("s"));
        assertNull(o.getString("nul"));
        assertNull(o.getString("missing"));
        assertEquals(0, o.getIntValue("code"));
        assertEquals(0, o.getIntValue("missing"));
        assertTrue(o.getBooleanValue("ok"));
        assertEquals(9007199254740993L, o.getLongValue("big"));
        assertTrue(o.containsKey("nul"));
        assertFalse(o.containsKey("missing"));
        JSONObject user = o.getJSONObject("data").getJSONObject("user");
        assertEquals("n", user.getString("name"));
        assertEquals("7", user.getString("id"));
        assertNull(o.getJSONObject("missing"));
        JSONArray list = o.getJSONArray("list");
        assertEquals(2, list.size());
        assertEquals("b", list.getJSONObject(1).getString("k"));
        assertTrue(o.getJSONArray("empty").isEmpty());
        assertEquals("n", JSONPath.eval(o, "$.data.user.name"));
        assertEquals("a", JSONPath.eval(o, "$.list[0].k"));

        JSONObject parsed = JSONObject.parseObject("{\"x\":1}");
        assertEquals(1, parsed.getIntValue("x"));
        JSONObject built = new JSONObject();
        built.put("a", "1");
        built.putAll(Map.of("b", 2));
        assertEquals(2, built.get("b"));
        JSONObject reparsed = JSON.parseObject(built.toJSONString());
        assertEquals("1", reparsed.getString("a"));
        assertEquals(reparsed.toJSONString(), JSON.toJSONString(reparsed));
        assertTrue(JSONObject.toJSONString(Map.of("k", "v")).contains("\"k\""));
        Pojo p = JSONObject.parseObject("{\"name\":\"zz\",\"age\":3}", Pojo.class);
        assertEquals("zz", p.getName());
        assertEquals(3, p.getAge());
    }

    public static class Pojo {
        private String name;
        private int age;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public int getAge() {
            return age;
        }

        public void setAge(int age) {
            this.age = age;
        }
    }
}
