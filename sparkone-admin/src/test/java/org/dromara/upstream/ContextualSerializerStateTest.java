package org.dromara.upstream;

import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.type.TypeFactory;
import org.dromara.common.sensitive.annotation.Sensitive;
import org.dromara.common.sensitive.core.SensitiveStrategy;
import org.dromara.common.sensitive.handler.SensitiveHandler;
import org.dromara.common.translation.annotation.Translation;
import org.dromara.common.translation.core.TranslationInterface;
import org.dromara.common.translation.core.handler.TranslationHandler;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.StringWriter;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S-09：SensitiveHandler / TranslationHandler 的 createContextual 不能把注解参数写到共享的序列化器单例上，
 * 否则并发序列化时脱敏策略、翻译类型会串，造成漏脱敏。
 */
@Tag("dev")
@Tag("prod")
class ContextualSerializerStateTest {

    static class Bean {
        @Sensitive(strategy = SensitiveStrategy.PHONE, roleKey = {"r1"}, perms = {"p1"})
        String phone;
        @Sensitive(strategy = SensitiveStrategy.EMAIL, roleKey = {"r2"}, perms = {"p2"})
        String email;
        @Translation(type = "t_a", other = "oa")
        String a;
        @Translation(type = "t_b", other = "ob")
        String b;
    }

    private static <A extends Annotation> BeanProperty prop(String field, Class<A> type, Class<?> rawType) throws Exception {
        A annotation = Bean.class.getDeclaredField(field).getAnnotation(type);
        BeanProperty p = Mockito.mock(BeanProperty.class);
        Mockito.when(p.getAnnotation(type)).thenReturn(annotation);
        Mockito.when(p.getType()).thenReturn(TypeFactory.defaultInstance().constructType(rawType));
        return p;
    }

    @Test
    void sensitiveCreateContextualReturnsIndependentInstances() throws Exception {
        SensitiveHandler shared = new SensitiveHandler();
        JsonSerializer<?> h1 = shared.createContextual(null, prop("phone", Sensitive.class, String.class));
        JsonSerializer<?> h2 = shared.createContextual(null, prop("email", Sensitive.class, String.class));
        assertNotSame(shared, h1);
        assertNotSame(h1, h2);
        assertEquals(SensitiveStrategy.PHONE, ReflectionTestUtils.getField(h1, "strategy"));
        assertEquals(SensitiveStrategy.EMAIL, ReflectionTestUtils.getField(h2, "strategy"));
        // 共享实例本身不应被污染
        assertEquals(null, ReflectionTestUtils.getField(shared, "strategy"));
    }

    @Test
    void sensitiveStateStaysIsolatedUnderConcurrency() throws Exception {
        SensitiveHandler shared = new SensitiveHandler();
        BeanProperty phone = prop("phone", Sensitive.class, String.class);
        BeanProperty email = prop("email", Sensitive.class, String.class);
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            final boolean usePhone = t % 2 == 0;
            results.add(pool.submit(() -> {
                start.await();
                for (int i = 0; i < 20000; i++) {
                    JsonSerializer<?> h = shared.createContextual(null, usePhone ? phone : email);
                    Object s = ReflectionTestUtils.getField(h, "strategy");
                    if (s != (usePhone ? SensitiveStrategy.PHONE : SensitiveStrategy.EMAIL)) {
                        return false;
                    }
                }
                return true;
            }));
        }
        start.countDown();
        for (Future<Boolean> f : results) {
            assertTrue(f.get(), "脱敏策略在并发下串了");
        }
        pool.shutdownNow();
    }

    @Test
    void translationCreateContextualReturnsIndependentInstancesAndStaysIsolated() throws Exception {
        TranslationHandler shared = new TranslationHandler();
        BeanProperty a = prop("a", Translation.class, String.class);
        BeanProperty b = prop("b", Translation.class, String.class);
        JsonSerializer<?> ha = shared.createContextual(null, a);
        JsonSerializer<?> hb = shared.createContextual(null, b);
        assertNotSame(ha, hb);
        assertEquals("t_a", ((Translation) ReflectionTestUtils.getField(ha, "translation")).type());
        assertEquals("t_b", ((Translation) ReflectionTestUtils.getField(hb, "translation")).type());
        assertEquals(null, ReflectionTestUtils.getField(shared, "translation"));
    }

    @Test
    void translationFailureFallsBackToOriginalValue() throws Exception {
        TranslationInterface<String> boom = (key, other) -> {
            throw new IllegalStateException("boom");
        };
        TranslationHandler.TRANSLATION_MAPPER.put("t_boom", boom);
        try {
            Translation t = new Translation() {
                @Override public Class<? extends Annotation> annotationType() { return Translation.class; }
                @Override public String type() { return "t_boom"; }
                @Override public String mapper() { return ""; }
                @Override public String other() { return ""; }
            };
            TranslationHandler handler = new TranslationHandler(t);
            StringWriter w = new StringWriter();
            ObjectMapper om = new ObjectMapper();
            try (var gen = om.getFactory().createGenerator(w)) {
                handler.serialize("raw-value", gen, null);
            }
            assertEquals("\"raw-value\"", w.toString());
        } finally {
            TranslationHandler.TRANSLATION_MAPPER.remove("t_boom");
        }
    }

    @Test
    void sameHandlerNotReusedAcrossProperties() throws Exception {
        SensitiveHandler shared = new SensitiveHandler();
        JsonSerializer<?> h1 = shared.createContextual(null, prop("phone", Sensitive.class, String.class));
        JsonSerializer<?> h1b = shared.createContextual(null, prop("phone", Sensitive.class, String.class));
        assertNotSame(h1, h1b);
        assertSame(SensitiveStrategy.PHONE, ReflectionTestUtils.getField(h1b, "strategy"));
    }
}
