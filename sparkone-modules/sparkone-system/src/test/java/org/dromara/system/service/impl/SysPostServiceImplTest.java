package org.dromara.system.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.system.domain.SysDept;
import org.dromara.system.domain.SysPost;
import org.dromara.system.domain.vo.SysPostVo;
import org.dromara.system.mapper.SysDeptMapper;
import org.dromara.system.mapper.SysPostMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("dev")
@DisplayName("岗位服务单元测试")
class SysPostServiceImplTest {

    @BeforeAll
    static void initMybatisLambdaCache() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysPost.class);
    }

    @Test
    @DisplayName("岗位选项包含当前部门及所有祖级部门并按距离排序")
    void selectPostOptionsByDeptId_childDept_includesAncestorsNearestFirst() {
        SysDept childDept = new SysDept();
        childDept.setDeptId(2054L);
        childDept.setAncestors("0,100,200");

        SysPostVo currentPost = post(3L, 2054L, 3);
        SysPostVo parentPost = post(2L, 200L, 2);
        SysPostVo rootPost = post(1L, 100L, 1);
        AtomicReference<LambdaQueryWrapper<SysPost>> postQuery = new AtomicReference<>();

        SysDeptMapper deptMapper = proxy(SysDeptMapper.class, (method, args) ->
            "selectById".equals(method.getName()) ? childDept : defaultValue(method.getReturnType()));
        SysPostMapper postMapper = proxy(SysPostMapper.class, (method, args) -> {
            if ("selectVoList".equals(method.getName())) {
                @SuppressWarnings("unchecked")
                LambdaQueryWrapper<SysPost> query = (LambdaQueryWrapper<SysPost>) args[0];
                postQuery.set(query);
                return List.of(rootPost, parentPost, currentPost);
            }
            return defaultValue(method.getReturnType());
        });

        SysPostServiceImpl service = new SysPostServiceImpl(postMapper, deptMapper, null);

        List<SysPostVo> result = service.selectPostOptionsByDeptId(2054L);

        assertThat(result).extracting(SysPostVo::getPostId).containsExactly(3L, 2L, 1L);
        assertThat(postQuery.get()).isNotNull();
        postQuery.get().getSqlSegment();
        assertThat(postQuery.get().getParamNameValuePairs().values()).contains(2054L, 200L, 100L);
    }

    private SysPostVo post(Long postId, Long deptId, Integer sort) {
        SysPostVo post = new SysPostVo();
        post.setPostId(postId);
        post.setDeptId(deptId);
        post.setPostSort(sort);
        return post;
    }

    @SuppressWarnings("unchecked")
    private <T> T proxy(Class<T> type, Invocation invocation) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
            (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    return switch (method.getName()) {
                        case "toString" -> type.getSimpleName() + "Proxy";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> null;
                    };
                }
                return invocation.invoke(method, args);
            });
    }

    private Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return '\0';
        }
        return 0;
    }

    @FunctionalInterface
    private interface Invocation {
        Object invoke(Method method, Object[] args);
    }
}
