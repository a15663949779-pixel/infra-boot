package com.example.framework.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RequestTraceTest {

    @AfterEach
    void clear() {
        MDC.clear();
    }

    @Test
    void requestHeaderMatchesLogsAndContextIsRestoredOnFailure() {
        MDC.put("reqId", "outer-context");
        var response = new MockHttpServletResponse();
        var filter = new RequestIdFilter();
        assertThrows(IOException.class, () -> filter.doFilter(new MockHttpServletRequest(), response,
                (request, reply) -> {
                    assertEquals(MDC.get("reqId"), response.getHeader("X-Request-ID"));
                    assertTrue(MDC.get("reqId").matches("[0-9a-f-]{36}"));
                    throw new IOException("simulated failure");
                }));
        assertEquals("outer-context", MDC.get("reqId"));
    }

    @Test
    void reusedWorkerGetsCapturedContextWithoutLeakingIntoNextTask() throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        var decorator = new MdcTaskDecorator();
        try {
            MDC.put("reqId", "request-one");
            var observed = new AtomicReference<String>();
            Runnable task = decorator.decorate(() -> {
                observed.set(MDC.get("reqId"));
                MDC.put("task-only", "temporary");
            });
            MDC.put("reqId", "request-two");
            worker.submit(task).get(5, TimeUnit.SECONDS);
            assertEquals("request-one", observed.get());
            assertNull(worker.submit(() -> MDC.get("reqId")).get(5, TimeUnit.SECONDS));
            assertNull(worker.submit(() -> MDC.get("task-only")).get(5, TimeUnit.SECONDS));
            assertEquals("request-two", MDC.get("reqId"));
        } finally {
            worker.shutdownNow();
        }
    }

    @Test
    void callerRunsPolicyKeepsTheCallingRequestsTraceEvenWhenAuditFails() {
        MDC.put("reqId", "captured-request");
        Runnable decorated = new MdcTaskDecorator().decorate(() -> {
            assertEquals("captured-request", MDC.get("reqId"));
            throw new IllegalStateException("audit failed");
        });
        MDC.put("reqId", "caller-request");
        assertThrows(IllegalStateException.class, decorated::run);
        assertEquals("caller-request", MDC.get("reqId"));
    }
}
