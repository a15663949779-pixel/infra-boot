package com.example.system.pagination;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.common.exception.GlobalExceptionHandler;
import com.example.common.security.LoginUser;
import com.example.framework.config.MybatisPlusConfig;
import com.example.framework.file.config.FileProperties;
import com.example.framework.file.manager.FileLifecycleCoordinator;
import com.example.framework.file.manager.FileStorageManager;
import com.example.framework.security.PermissionService;
import com.example.system.controller.*;
import com.example.system.domain.entity.*;
import com.example.system.log.AuditSanitizer;
import com.example.system.mapper.*;
import com.example.system.security.AuthorizationScope;
import com.example.system.service.SysFileService;
import com.example.system.service.impl.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.session.SqlSession;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real mapper SQL, count/limit interceptor and HTTP binding against an isolated database. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SystemPaginationIntegrationTest {
    private SqlSession session;
    private MockMvc mvc;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeAll
    void setupDatabase() throws Exception {
        JdbcDataSource datasource = new JdbcDataSource();
        datasource.setURL("jdbc:h2:mem:pagination;MODE=MySQL;DB_CLOSE_DELAY=-1");
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(datasource);
        factory.setConfiguration(new MybatisConfiguration());
        factory.setPlugins(new MybatisPlusConfig().mybatisPlusInterceptor());
        var sessions = factory.getObject();
        for (Class<?> mapper : List.of(SysUserMapper.class, SysRoleMapper.class, SysDictTypeMapper.class,
                SysDictDataMapper.class, SysOperLogMapper.class, SysFileMapper.class, SysFileCleanupLogMapper.class)) {
            sessions.getConfiguration().addMapper(mapper);
        }
        try (Connection connection = datasource.getConnection()) {
            for (Class<?> entity : List.of(SysUser.class, SysRole.class, SysDictType.class,
                    SysDictData.class, SysOperLog.class, SysFile.class, SysFileCleanupLog.class)) {
                seedTable(connection, entity);
            }
        }
        session = sessions.openSession(true);
        var scope = mock(AuthorizationScope.class);
        var users = new SysUserServiceImpl(mock(SysUserRoleMapper.class), session.getMapper(SysFileMapper.class),
                mock(SysFileService.class), mock(PasswordEncoder.class), scope);
        bind(users, SysUserMapper.class);
        var roles = new SysRoleServiceImpl(mock(SysRoleMenuMapper.class), mock(SysUserRoleMapper.class), scope);
        bind(roles, SysRoleMapper.class);
        var types = new SysDictTypeServiceImpl();
        bind(types, SysDictTypeMapper.class);
        var data = new SysDictDataServiceImpl(mock(StringRedisTemplate.class), json);
        bind(data, SysDictDataMapper.class);
        var logs = new SysOperLogServiceImpl(new AuditSanitizer(json));
        bind(logs, SysOperLogMapper.class);
        var files = new SysFileServiceImpl(mock(FileStorageManager.class), mock(FileLifecycleCoordinator.class), new PermissionService());
        bind(files, SysFileMapper.class);
        var cleanup = new FileCleanupServiceImpl(files, session.getMapper(SysFileMapper.class),
                session.getMapper(SysFileCleanupLogMapper.class), mock(FileStorageManager.class), new FileProperties(),
                mock(FileLifecycleCoordinator.class), new PermissionService());
        mvc = MockMvcBuilders.standaloneSetup(new SysUserController(users), new SysRoleController(roles),
                new SysDictTypeController(types, data), new SysDictDataController(data),
                new SysOperLogController(logs), new SysFileController(files, cleanup))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @BeforeEach
    void login() {
        LoginUser user = LoginUser.builder().userId(1L).username("admin").permissions(Set.of()).build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @AfterAll void close() { if (session != null) session.close(); }

    @ParameterizedTest
    @ValueSource(strings = {"/system/user", "/system/role", "/system/dict/type/list", "/system/dict/data/list",
            "/system/operlog/list", "/system/file/list", "/system/file/cleanup/logs"})
    void pageTwoUsesDatabasePaginationAndUnifiedContract(String path) throws Exception {
        mvc.perform(get(path).param("dictType", "test").param("pageNum", "2").param("pageSize", "10"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(25))
                .andExpect(jsonPath("$.data.pageNum").value(2))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.list.length()").value(10))
                .andExpect(jsonPath("$.data.records").doesNotExist());
        var first = readPage(path, 1);
        var second = readPage(path, 2);
        Set<String> firstRows = new HashSet<>();
        first.forEach(row -> firstRows.add(row.toString()));
        second.forEach(row -> assertFalse(firstRows.contains(row.toString()), "Pages must not overlap when timestamps/sort values tie"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/system/user", "/system/role", "/system/dict/type/list", "/system/dict/data/list",
            "/system/operlog/list", "/system/file/list", "/system/file/cleanup/logs"})
    void limitsSizeAndHandlesOutOfRangePages(String path) throws Exception {
        mvc.perform(get(path).param("dictType", "test").param("pageSize", "1000"))
                .andExpect(jsonPath("$.data.pageSize").value(100))
                .andExpect(jsonPath("$.data.list.length()").value(25));
        mvc.perform(get(path).param("dictType", "test").param("pageNum", "999").param("pageSize", "10"))
                .andExpect(jsonPath("$.data.pageNum").value(1))
                .andExpect(jsonPath("$.data.list.length()").value(10));
        mvc.perform(get(path).param("dictType", "test").param("pageNum", "0").param("pageSize", "-1"))
                .andExpect(jsonPath("$.data.pageNum").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(10));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/system/user", "/system/role", "/system/dict/type/list", "/system/dict/data/list",
            "/system/operlog/list", "/system/file/list", "/system/file/cleanup/logs"})
    void rejectsSqlExpressionsInSortKeys(String path) throws Exception {
        mvc.perform(get(path).param("dictType", "test").param("orderBy", "id desc; select 1"))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void filtersAreCountedBeforePaginationAndDatesRemainInclusive() throws Exception {
        mvc.perform(get("/system/dict/type/list").param("dictName", "type-2").param("pageSize", "3"))
                .andExpect(jsonPath("$.data.total").value(7)).andExpect(jsonPath("$.data.list.length()").value(3));
        mvc.perform(get("/system/operlog/list").param("beginTime", "2026-10-20").param("endTime", "2026-10-20"))
                .andExpect(jsonPath("$.data.total").value(25));
        mvc.perform(get("/system/operlog/list").param("beginTime", "2026-10-21"))
                .andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/system/dict/data/list"))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void explicitAllowedSortUsesMappedColumn() throws Exception {
        mvc.perform(get("/system/file/list").param("orderBy", "fileId").param("isAsc", "true").param("pageNum", "2"))
                .andExpect(jsonPath("$.data.list[0].fileId").value(11));
    }

    @Test
    void emptyResultsHavePageOneAndDeletingLastPageFallsBack() throws Exception {
        mvc.perform(get("/system/dict/type/list").param("dictName", "missing-type").param("pageNum", "999"))
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.pageNum").value(1))
                .andExpect(jsonPath("$.data.list.length()").value(0));
        Connection connection = session.getConnection();
        connection.setAutoCommit(false);
        try {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM sys_user WHERE id > 20");
            }
            session.clearCache();
            mvc.perform(get("/system/user").param("pageNum", "3").param("pageSize", "10"))
                    .andExpect(jsonPath("$.data.total").value(20))
                    .andExpect(jsonPath("$.data.pageNum").value(1))
                    .andExpect(jsonPath("$.data.list.length()").value(10));
        } finally {
            connection.rollback();
            connection.setAutoCommit(true);
            session.clearCache();
        }
    }

    private JsonNode readPage(String path, int page) throws Exception {
        var response = mvc.perform(get(path).param("dictType", "test").param("pageNum", Integer.toString(page)))
                .andReturn().getResponse();
        return json.readTree(response.getContentAsString()).path("data").path("list");
    }
    private void bind(Object service, Class<?> mapper) {
        ReflectionTestUtils.setField(service, "baseMapper", session.getMapper(mapper));
    }
    private void seedTable(Connection connection, Class<?> entity) throws Exception {
        TableInfo table = TableInfoHelper.getTableInfo(entity);
        var fields = table.getFieldList();
        String columns = fields.stream().map(field -> field.getColumn() + " " + sqlType(field.getPropertyType()))
                .collect(Collectors.joining(","));
        try (var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + table.getTableName() + " (" + table.getKeyColumn() + " BIGINT PRIMARY KEY," + columns + ")");
        }
        String names = table.getKeyColumn() + "," + fields.stream().map(field -> field.getColumn()).collect(Collectors.joining(","));
        String placeholders = String.join(",", Collections.nCopies(fields.size() + 1, "?"));
        try (var insert = connection.prepareStatement("INSERT INTO " + table.getTableName() + " (" + names + ") VALUES (" + placeholders + ")")) {
            for (long id = 1; id <= 25; id++) {
                insert.setLong(1, id);
                int index = 2;
                for (var field : fields) insert.setObject(index++, fieldValue(field.getProperty(), field.getPropertyType(), id));
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }
    private String sqlType(Class<?> type) {
        if (type == LocalDateTime.class) return "TIMESTAMP";
        if (type == Long.class) return "BIGINT";
        if (type == Integer.class) return "INT";
        return "VARCHAR(5000)";
    }
    private Object fieldValue(String property, Class<?> type, long id) {
        if (type == LocalDateTime.class) return LocalDateTime.of(2026, 10, 20, 12, 0);
        if (type == Long.class) return id;
        if (type == Integer.class) return Set.of("deleted", "sort", "dictSort").contains(property) ? 0 : 1;
        return switch (property) {
            case "dictType" -> "test";
            case "dictName" -> "type-" + id;
            case "operParam", "jsonResult" -> "{}";
            default -> "entry-" + id;
        };
    }
}
