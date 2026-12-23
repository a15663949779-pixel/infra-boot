package com.example.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.common.core.PageResult;
import com.example.system.domain.dto.DictDataQueryDTO;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.common.core.CacheConstants;
import com.example.system.domain.entity.SysDictData;
import com.example.system.mapper.SysDictDataMapper;
import com.example.system.service.SysDictDataService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.Duration;

import java.util.Map;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SysDictDataServiceImpl extends ServiceImpl<SysDictDataMapper, SysDictData> implements SysDictDataService {

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private static final String GLOBAL_REVISION = CacheConstants.SYS_DICT_KEY + "revision:global";
    private static final String TYPE_REVISION = CacheConstants.SYS_DICT_KEY + "revision:type:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    @Override
    public PageResult<SysDictData> listPage(DictDataQueryDTO query) {
        LambdaQueryWrapper<SysDictData> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(query.getDictType()), SysDictData::getDictType, query.getDictType())
               .like(StringUtils.hasText(query.getDictLabel()), SysDictData::getDictLabel, query.getDictLabel())
               .eq(query.getStatus() != null, SysDictData::getStatus, query.getStatus())
               .orderByAsc(SysDictData::getDictSort).orderByAsc(SysDictData::getDictCode);
        return PageResult.build(this.page(query.toPage(Map.of(
                "dictCode", "dict_code", "dictSort", "dict_sort",
                "dictLabel", "dict_label", "createTime", "create_time")), wrapper));
    }

    @Override
    public List<SysDictData> selectDictDataByType(String dictType) {
        if (!StringUtils.hasText(dictType) || dictType.length() > 100) return List.of();
        // A transaction may hold an older database snapshot than the current cache revision.
        if (TransactionSynchronizationManager.isActualTransactionActive()) return baseMapper.selectEnabledByType(dictType);
        String cacheKey = null;
        try {
            List<String> revisions = stringRedisTemplate.opsForValue().multiGet(List.of(GLOBAL_REVISION, TYPE_REVISION + dictType));
            String global = revisions == null || revisions.get(0) == null ? "0" : revisions.get(0);
            String type = revisions == null || revisions.get(1) == null ? "0" : revisions.get(1);
            cacheKey = CacheConstants.SYS_DICT_KEY + "data:" + global + ":" + type + ":" + dictType;
            String cacheJson = stringRedisTemplate.opsForValue().get(cacheKey);
            if (StringUtils.hasText(cacheJson)) {
                return objectMapper.readValue(cacheJson, new TypeReference<List<SysDictData>>() {});
            }
        } catch (DataAccessException | JsonProcessingException e) {
            log.warn("字典缓存不可用，回退数据库: {}", dictType);
        }

        List<SysDictData> dbList = baseMapper.selectEnabledByType(dictType);
        if (cacheKey != null) {
            try {
                // Empty dictionaries are cached too; stale readers can only fill their old revision.
                stringRedisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(dbList), CACHE_TTL);
            } catch (DataAccessException | JsonProcessingException e) {
                log.warn("字典缓存写入失败: {}", dictType);
            }
        }
        return dbList;
    }

    @Override
    public void clearDictCache(String dictType) {
        if (StringUtils.hasText(dictType)) afterCommit(() -> stringRedisTemplate.opsForValue().increment(TYPE_REVISION + dictType));
    }

    @Override
    public void clearAllCache() {
        // O(1) invalidation; obsolete entries expire naturally instead of blocking Redis with KEYS.
        afterCommit(() -> stringRedisTemplate.opsForValue().increment(GLOBAL_REVISION));
    }

    private void afterCommit(Runnable action) {
        Runnable safe = () -> {
            try { action.run(); }
            catch (DataAccessException ex) { log.error("字典缓存刷新失败，缓存将在五分钟内过期"); }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { safe.run(); }
            });
        } else {
            safe.run();
        }
    }
}
