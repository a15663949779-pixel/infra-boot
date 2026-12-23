package com.example.framework.config;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.*;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.*;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SqlExecutionLogInterceptorTest {
    private final Logger logger = (Logger) LoggerFactory.getLogger("sql.monitor");
    private final ListAppender<ILoggingEvent> capture = new ListAppender<>();

    @BeforeEach void capture() { capture.start(); logger.addAppender(capture); }
    @AfterEach void detach() { logger.detachAppender(capture); capture.stop(); }

    @Test void summaryDoesNotResolveSqlOrReadBindings() throws Throwable {
        var reads = new AtomicInteger();
        var statement = statement(parameter -> { reads.incrementAndGet(); throw new IllegalStateException(); });
        var executor = mock(Executor.class);
        var parameter = Map.of("password", "never-log-this-password");
        when(executor.update(statement, parameter)).thenReturn(1);
        assertEquals(1, interceptor("summary").intercept(invocation(executor, statement, parameter)));
        assertEquals(0, reads.get());
        assertFalse(messages().contains("password"));
    }

    @Test void detailMasksEmbeddedLiteralsAndNeverPrintsBindingsOrDatabaseFailureMessages() throws Throwable {
        var configuration = new Configuration();
        var statement = statement(parameter -> new BoundSql(configuration,
                "update sys_user set password = ?, nickname='literal-secret' where username=\"quoted-secret\"",
                List.of(), parameter));
        var executor = mock(Executor.class);
        var parameter = Map.of("password", "bound-secret");
        when(executor.update(statement, parameter)).thenThrow(new IllegalStateException("Duplicate value 'error-secret'"));
        assertThrows(Throwable.class, () -> interceptor("detail").intercept(invocation(executor, statement, parameter)));
        String messages = messages();
        assertTrue(messages.contains("FAILED"));
        assertTrue(messages.contains("bindings=[redacted]"));
        for (String secret : List.of("literal-secret", "quoted-secret", "bound-secret", "error-secret"))
            assertFalse(messages.contains(secret));
    }

    @Test void brokenSqlFormattingCannotChangeSuccessfulDatabaseResult() throws Throwable {
        var statement = statement(parameter -> { throw new IllegalStateException("formatting failed"); });
        var executor = mock(Executor.class);
        when(executor.update(statement, null)).thenReturn(3);
        assertEquals(3, interceptor("detail").intercept(invocation(executor, statement, null)));
        assertTrue(messages().contains("[unavailable]"));
    }

    private SqlExecutionLogInterceptor interceptor(String mode) {
        var properties = new SqlLogProperties(); properties.setMode(mode);
        return new SqlExecutionLogInterceptor(properties);
    }
    private MappedStatement statement(SqlSource source) {
        return new MappedStatement.Builder(new Configuration(), "test.mapper.update", source, SqlCommandType.UPDATE).build();
    }
    private Invocation invocation(Executor executor, MappedStatement statement, Object parameter) throws Exception {
        return new Invocation(executor, Executor.class.getMethod("update", MappedStatement.class, Object.class),
                new Object[]{statement, parameter});
    }
    private String messages() { return capture.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", String::concat); }
}
