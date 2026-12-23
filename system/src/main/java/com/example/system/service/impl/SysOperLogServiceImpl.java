package com.example.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.common.core.PageResult;
import com.example.common.exception.BusinessException;
import com.example.system.domain.dto.OperLogQueryDTO;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.system.domain.entity.SysOperLog;
import com.example.system.mapper.SysOperLogMapper;
import com.example.system.service.SysOperLogService;
import com.example.system.log.AuditSanitizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SysOperLogServiceImpl extends ServiceImpl<SysOperLogMapper, SysOperLog>
        implements SysOperLogService {

    private final AuditSanitizer auditSanitizer;

    @Override
    public void addLog(SysOperLog operLog) {
        operLog.setOperParam(auditSanitizer.sanitizeStoredJson(operLog.getOperParam()));
        operLog.setJsonResult(auditSanitizer.sanitizeStoredJson(operLog.getJsonResult()));
        save(operLog);
    }

    @Override
    public PageResult<SysOperLog> listLogs(OperLogQueryDTO query) {
        if (query.getBeginTime() != null && query.getEndTime() != null
                && query.getBeginTime().isAfter(query.getEndTime())) {
            throw new BusinessException(400, "开始日期不能晚于结束日期");
        }
        LambdaQueryWrapper<SysOperLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(query.getTitle()), SysOperLog::getTitle, query.getTitle())
                .like(StringUtils.hasText(query.getOperName()), SysOperLog::getOperName, query.getOperName())
                .eq(StringUtils.hasText(query.getBusinessType()), SysOperLog::getBusinessType, query.getBusinessType())
                .eq(query.getStatus() != null, SysOperLog::getStatus, query.getStatus());

        if (query.getBeginTime() != null) {
            LocalDateTime start = LocalDateTime.of(query.getBeginTime(), LocalTime.MIN);
            wrapper.ge(SysOperLog::getOperTime, start);
        }
        if (query.getEndTime() != null) {
            LocalDateTime end = LocalDateTime.of(query.getEndTime(), LocalTime.MAX);
            wrapper.le(SysOperLog::getOperTime, end);
        }

        wrapper.orderByDesc(SysOperLog::getOperTime).orderByDesc(SysOperLog::getId);
        Page<SysOperLog> result = page(query.toPage(Map.of("id", "id", "operTime", "oper_time",
                "costTime", "cost_time", "operName", "oper_name", "status", "status")), wrapper);
        result.getRecords().forEach(entry -> {
            entry.setOperParam(auditSanitizer.sanitizeStoredJson(entry.getOperParam()));
            entry.setJsonResult(auditSanitizer.sanitizeStoredJson(entry.getJsonResult()));
        });
        return PageResult.build(result);
    }

    @Override
    public void deleteLogByIds(Long[] ids) {
        if (ids != null && ids.length > 0) {
            removeByIds(Arrays.asList(ids));
        }
    }

    @Override
    public void cleanAllLogs() {
        remove(new LambdaQueryWrapper<>());
    }
}
