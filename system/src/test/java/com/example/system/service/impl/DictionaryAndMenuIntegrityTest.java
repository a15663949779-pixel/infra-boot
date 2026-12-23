package com.example.system.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.common.exception.BusinessException;
import com.example.system.controller.SysDictDataController;
import com.example.system.controller.SysDictTypeController;
import com.example.system.domain.dto.MenuSaveDTO;
import com.example.system.domain.entity.*;
import com.example.system.mapper.*;
import com.example.system.security.AuthorizationScope;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Exercises real mapper mutations and transaction callbacks, including cache/read races. */
class DictionaryAndMenuIntegrityTest {
    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;
    private SysDictDataServiceImpl data;
    private SysDictTypeController typesController;
    private SysDictDataController dataController;
    private SysMenuServiceImpl menus;
    private final Map<String, String> cache = new HashMap<>();
    private ValueOperations<String, String> values;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() throws Exception {
        var datasource = new JdbcDataSource();
        datasource.setURL("jdbc:h2:mem:integrity-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(datasource);
        jdbc.execute("""
                create table sys_dict_type(dict_id bigint auto_increment primary key, dict_name varchar(100),
                  dict_type varchar(100) unique, status int, remark varchar(500), create_time timestamp,
                  update_time timestamp, deleted int default 0)
                """);
        jdbc.execute("""
                create table sys_dict_data(dict_code bigint auto_increment primary key, dict_sort int,
                  dict_label varchar(100), dict_value varchar(100), dict_type varchar(100), css_class varchar(100),
                  list_class varchar(100), is_default int, status int, remark varchar(500), create_time timestamp,
                  update_time timestamp, deleted int default 0)
                """);
        jdbc.execute("""
                create table sys_menu(id bigint auto_increment primary key, parent_id bigint, menu_name varchar(100),
                  path varchar(200), component varchar(100), perms varchar(100), icon varchar(100), menu_type int,
                  visible int, sort int, status int, create_time timestamp, update_time timestamp, deleted int default 0)
                """);
        jdbc.execute("create table sys_role_menu(role_id bigint, menu_id bigint)");
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(datasource);
        factory.setConfiguration(new MybatisConfiguration());
        var sessions = factory.getObject();
        for (var mapper : List.of(SysDictTypeMapper.class, SysDictDataMapper.class, SysMenuMapper.class, SysRoleMenuMapper.class))
            sessions.getConfiguration().addMapper(mapper);
        var template = new SqlSessionTemplate(sessions);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(datasource));
        var redis = mock(StringRedisTemplate.class); values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.multiGet(anyCollection())).thenAnswer(call -> call.<Collection<String>>getArgument(0).stream().map(cache::get).toList());
        when(values.get(anyString())).thenAnswer(call -> cache.get(call.<String>getArgument(0)));
        when(values.increment(anyString())).thenAnswer(call -> {
            String key = call.getArgument(0); long next = Long.parseLong(cache.getOrDefault(key, "0")) + 1;
            cache.put(key, Long.toString(next)); return next;
        });
        doAnswer(call -> { cache.put(call.getArgument(0), call.getArgument(1)); return null; })
                .when(values).set(anyString(), anyString(), any(Duration.class));
        data = new SysDictDataServiceImpl(redis, new ObjectMapper());
        ReflectionTestUtils.setField(data, "baseMapper", template.getMapper(SysDictDataMapper.class));
        var types = new SysDictTypeServiceImpl();
        ReflectionTestUtils.setField(types, "baseMapper", template.getMapper(SysDictTypeMapper.class));
        typesController = new SysDictTypeController(types, data);
        dataController = new SysDictDataController(data);
        ReflectionTestUtils.setField(dataController, "dictTypeService", types);
        menus = new SysMenuServiceImpl(mock(AuthorizationScope.class));
        ReflectionTestUtils.setField(menus, "baseMapper", template.getMapper(SysMenuMapper.class));
        ReflectionTestUtils.setField(menus, "roleMenuMapper", template.getMapper(SysRoleMenuMapper.class));
        jdbc.update("insert into sys_dict_type(dict_id, dict_name, dict_type, status) values(1,'State','test_state',1)");
        jdbc.update("insert into sys_dict_data(dict_code,dict_sort,dict_label,dict_value,dict_type,status) values(1,0,'Active','A','test_state',1)");
        jdbc.update("insert into sys_menu(id,parent_id,menu_name,menu_type,sort,status) values(10,0,'Root',0,0,1),(11,10,'Child',1,0,1),(12,11,'Action',2,0,1)");
    }

    @Test void renamingDictionaryTypeMovesItemsAndInvalidatesOldAndNewOptionsAfterCommit() {
        assertEquals(1, data.selectDictDataByType("test_state").size());
        transaction.executeWithoutResult(status -> typesController.edit(type("renamed_state", 1)));
        assertTrue(data.selectDictDataByType("test_state").isEmpty());
        assertEquals("A", data.selectDictDataByType("renamed_state").get(0).getDictValue());
        assertEquals("renamed_state", jdbc.queryForObject("select dict_type from sys_dict_data where dict_code=1", String.class));
    }

    @Test void disabledTypeNoLongerReturnsEnabledItemsAndCanBeReenabled() {
        assertEquals(1, data.selectDictDataByType("test_state").size());
        transaction.executeWithoutResult(status -> typesController.edit(type("test_state", 0)));
        assertTrue(data.selectDictDataByType("test_state").isEmpty());
        transaction.executeWithoutResult(status -> typesController.edit(type("test_state", 1)));
        assertEquals(1, data.selectDictDataByType("test_state").size());
    }

    @Test void deletingTypeDeletesItsItemsAndCannotLeaveOrphanOptions() {
        data.selectDictDataByType("test_state");
        transaction.executeWithoutResult(status -> typesController.remove(new Long[]{1L}));
        assertTrue(data.selectDictDataByType("test_state").isEmpty());
        assertEquals(1, jdbc.queryForObject("select deleted from sys_dict_data where dict_code=1", Integer.class));
    }

    @Test void rollbackDoesNotAdvanceCacheRevisionOrChangePersistedData() {
        data.selectDictDataByType("test_state");
        var before = new HashMap<>(cache);
        transaction.executeWithoutResult(status -> { typesController.edit(type("test_state", 0)); status.setRollbackOnly(); });
        assertEquals(before, cache);
        assertEquals(1, data.selectDictDataByType("test_state").size());
    }

    @Test void staleReaderCannotRefillTheCurrentCacheGeneration() {
        data.selectDictDataByType("test_state");
        String staleKey = cache.keySet().stream().filter(key -> key.startsWith("sys_dict:data:")).findFirst().orElseThrow();
        String staleJson = cache.get(staleKey);
        transaction.executeWithoutResult(status -> typesController.edit(type("test_state", 0)));
        cache.put(staleKey, staleJson); // Simulate a previously started query filling after the commit.
        assertTrue(data.selectDictDataByType("test_state").isEmpty());
    }

    @Test void unavailableRedisFallsBackToDatabaseAndCannotReportCommittedWriteAsFailure() {
        when(values.multiGet(anyCollection())).thenThrow(new DataAccessResourceFailureException("offline"));
        assertEquals(1, data.selectDictDataByType("test_state").size());
        when(values.increment(anyString())).thenThrow(new DataAccessResourceFailureException("offline"));
        assertDoesNotThrow(() -> transaction.executeWithoutResult(status -> typesController.edit(type("test_state", 0))));
        assertEquals(0, jdbc.queryForObject("select status from sys_dict_type where dict_id=1", Integer.class));
    }

    @Test void itemCannotMoveToMissingTypeAndCannotBypassDeleteGuardsWithDeletedField() {
        var item = item(); item.setDictType("missing");
        assertThrows(BusinessException.class, () -> dataController.edit(item));
        item.setDictType("test_state"); item.setDeleted(1);
        dataController.edit(item);
        assertEquals(0, jdbc.queryForObject("select deleted from sys_dict_data where dict_code=1", Integer.class));
    }

    @Test void menuCannotMoveUnderSelfDescendantMissingNodeOrButton() {
        for (Long parent : List.of(10L, 11L, 12L, 999L)) {
            var dto = menu(10L, parent, 0);
            assertThrows(BusinessException.class, () -> transaction.executeWithoutResult(status -> menus.updateMenu(dto)));
        }
        assertEquals(0L, jdbc.queryForObject("select parent_id from sys_menu where id=10", Long.class));
    }

    @Test void menuWithChildrenCannotBeDeletedOrConvertedToButtonAndLeafDeletionRemovesRoleLinks() {
        assertThrows(BusinessException.class, () -> menus.deleteMenu(10L));
        assertThrows(BusinessException.class, () -> menus.updateMenu(menu(11L, 10L, 2)));
        jdbc.update("insert into sys_role_menu(role_id,menu_id) values(2,12),(3,12)");
        transaction.executeWithoutResult(status -> menus.deleteMenu(12L));
        assertEquals(0, jdbc.queryForObject("select count(*) from sys_role_menu where menu_id=12", Integer.class));
    }

    @Test void legacyCyclesAreRenderedAsFiniteRootsAndRetainTheirValidDescendants() {
        var a = node(1L, 2L, 3); var b = node(2L, 1L, 1); var child = node(3L, 1L, 2);
        var orphan = node(4L, 999L, 0); var self = node(5L, 5L, 4);
        var result = menus.buildMenuTree(List.of(a, b, child, orphan, self));
        assertEquals(List.of(4L, 2L, 1L, 5L), result.stream().map(com.example.system.domain.vo.MenuTreeVO::getId).toList());
        assertEquals(3L, result.get(2).getChildren().get(0).getId());
        assertDoesNotThrow(() -> new ObjectMapper().writeValueAsString(result));
    }

    private SysDictType type(String key, int status) {
        var type = new SysDictType(); type.setDictId(1L); type.setDictName("State"); type.setDictType(key); type.setStatus(status); return type;
    }
    private SysDictData item() {
        var item = new SysDictData(); item.setDictCode(1L); item.setDictType("test_state"); item.setDictLabel("Active");
        item.setDictValue("A"); item.setStatus(1); return item;
    }
    private MenuSaveDTO menu(Long id, Long parent, int kind) {
        var dto = new MenuSaveDTO(); dto.setId(id); dto.setParentId(parent); dto.setMenuName("Menu"); dto.setMenuType(kind); return dto;
    }
    private SysMenu node(Long id, Long parent, int sort) {
        var node = new SysMenu(); node.setId(id); node.setParentId(parent); node.setSort(sort); return node;
    }
}
