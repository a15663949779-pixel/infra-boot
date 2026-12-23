package com.example.system.service;

import com.example.common.core.PageResult;
import com.example.system.domain.dto.OperLogQueryDTO;
import com.baomidou.mybatisplus.extension.service.IService;
import com.example.system.domain.entity.SysOperLog;

public interface SysOperLogService extends IService<SysOperLog> {

    void addLog(SysOperLog operLog);

    PageResult<SysOperLog> listLogs(OperLogQueryDTO query);

    void deleteLogByIds(Long[] ids);

    void cleanAllLogs();
}
