package com.example.framework.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.*;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@Component
@EnableConfigurationProperties(SqlLogProperties.class)
@Intercepts({
        @Signature(type = Executor.class, method = "update", args = {MappedStatement.class, Object.class}),
        @Signature(type = Executor.class, method = "query", args = {
                MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class
        }),
        @Signature(type = Executor.class, method = "query", args = {
                MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class,
                org.apache.ibatis.cache.CacheKey.class, BoundSql.class
        })
})
public class SqlExecutionLogInterceptor implements Interceptor {
    private static final Logger log = LoggerFactory.getLogger("sql.monitor");
    // Prepared bindings are never inspected; dynamically embedded SQL literals are hidden too.
    private static final Pattern LITERALS = Pattern.compile("'(?:''|\\\\.|[^'\\\\])*'|\"(?:\"\"|\\\\.|[^\"\\\\])*\"");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private final SqlLogProperties properties;

    public SqlExecutionLogInterceptor(SqlLogProperties properties) {
        this.properties = properties;
    }

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        String mode = properties.getMode();
        if ("off".equalsIgnoreCase(mode) || !log.isInfoEnabled()) return invocation.proceed();
        long started = System.nanoTime();
        MappedStatement statement = (MappedStatement) invocation.getArgs()[0];
        Throwable failure = null;
        try {
            return invocation.proceed();
        } catch (Throwable ex) {
            failure = ex;
            throw ex;
        } finally {
            long cost = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            String status = failure == null ? "SUCCESS" : "FAILED";
            // JDBC exception messages can contain rejected credentials and submitted values.
            if ("detail".equalsIgnoreCase(mode)) {
                String sql = "[unavailable]";
                try {
                    Object[] args = invocation.getArgs();
                    BoundSql bound = args.length >= 6 && args[5] instanceof BoundSql existing
                            ? existing : statement.getBoundSql(args[1]);
                    sql = WHITESPACE.matcher(LITERALS.matcher(bound.getSql()).replaceAll("'***'")).replaceAll(" ").trim();
                } catch (RuntimeException ignored) {
                    // Logging must not turn a successful SQL operation into a failure.
                }
                log.info("[SQL] {} | {} ms | {} | SQL={} | bindings=[redacted]", statement.getId(), cost, status, sql);
            } else {
                log.info("[SQL] {} | {} ms | {}", statement.getId(), cost, status);
            }
        }
    }
}
