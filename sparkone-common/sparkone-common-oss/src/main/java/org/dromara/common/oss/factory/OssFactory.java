package org.dromara.common.oss.factory;

import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.constant.CacheNames;
import org.dromara.common.core.utils.SpringUtils;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.json.utils.JsonUtils;
import org.dromara.common.oss.constant.OssConstant;
import org.dromara.common.oss.core.OssClient;
import org.dromara.common.oss.exception.OssException;
import org.dromara.common.oss.properties.OssProperties;
import org.dromara.common.redis.utils.CacheUtils;
import org.dromara.common.redis.utils.RedisUtils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 文件上传Factory
 *
 * @author Lion Li
 */
@Slf4j
public class OssFactory {

    private static final Map<String, OssClient> CLIENT_CACHE = new ConcurrentHashMap<>();
    private static final ReentrantLock LOCK = new ReentrantLock();
    private static volatile boolean initialized = false;

    /**
     * 获取默认实例
     */
    public static OssClient instance() {
        // 首次使用时自动初始化 OSS 配置
        ensureInitialized();

        // 获取redis 默认类型
        String configKey = RedisUtils.getCacheObject(OssConstant.DEFAULT_CONFIG_KEY);
        if (StringUtils.isEmpty(configKey)) {
            throw new OssException("文件存储服务类型无法找到!");
        }
        return instance(configKey);
    }

    /** 获取系统当前默认对象存储配置，供需要分片等底层操作的服务使用。 */
    public static OssProperties defaultProperties() {
        ensureInitialized();
        String configKey = RedisUtils.getCacheObject(OssConstant.DEFAULT_CONFIG_KEY);
        if (StringUtils.isEmpty(configKey)) {
            throw new OssException("文件存储服务类型无法找到!");
        }
        return properties(configKey);
    }

    /**
     * 确保 OSS 配置已初始化（懒加载）
     */
    private static void ensureInitialized() {
        if (!initialized) {
            LOCK.lock();
            try {
                if (!initialized) {
                    try {
                        // 通过 Spring 容器获取 ISysOssConfigService 并初始化
                        Object ossConfigService = SpringUtils.getBean("sysOssConfigServiceImpl");
                        if (ossConfigService != null) {
                            // 使用反射调用 init 方法
                            ossConfigService.getClass().getMethod("init").invoke(ossConfigService);
                            log.info("OSS配置延迟加载成功");
                            initialized = true;
                        }
                    } catch (Exception e) {
                        log.warn("OSS配置延迟加载失败，可能是首次使用前未配置: {}", e.getMessage());
                        // 不抛出异常，允许继续执行，如果真的需要 OSS 会在后续抛出异常
                        initialized = true; // 标记为已尝试初始化，避免重复尝试
                    }
                }
            } finally {
                LOCK.unlock();
            }
        }
    }

    /**
     * 根据类型获取实例
     */
    public static OssClient instance(String configKey) {
        ensureInitialized();
        OssProperties properties = properties(configKey);
        // 使用租户标识避免多个租户相同key实例覆盖
        String key = configKey;
        if (StringUtils.isNotBlank(properties.getTenantId())) {
            key = properties.getTenantId() + ":" + configKey;
        }
        OssClient client = CLIENT_CACHE.get(key);
        // 客户端不存在或配置不相同则重新构建
        if (client == null || !client.checkPropertiesSame(properties)) {
            LOCK.lock();
            try {
                client = CLIENT_CACHE.get(key);
                if (client == null || !client.checkPropertiesSame(properties)) {
                    CLIENT_CACHE.put(key, new OssClient(configKey, properties));
                    log.info("创建OSS实例 key => {}", configKey);
                    return CLIENT_CACHE.get(key);
                }
            } finally {
                LOCK.unlock();
            }
        }
        return client;
    }

    private static OssProperties properties(String configKey) {
        String json = CacheUtils.get(CacheNames.SYS_OSS_CONFIG, configKey);
        if (json == null) {
            throw new OssException("系统异常, '" + configKey + "'配置信息不存在!");
        }
        return JsonUtils.parseObject(json, OssProperties.class);
    }

}
