package com.example.system.controller;

import com.example.common.core.PageResult;
import com.example.system.domain.dto.OperLogQueryDTO;
import com.example.common.annotation.Log;
import com.example.common.core.Result;
import com.example.common.enums.BusinessType;
import com.example.system.domain.entity.SysOperLog;
import com.example.system.service.SysOperLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/system/operlog")
@RequiredArgsConstructor
public class SysOperLogController {

    private final SysOperLogService sysOperLogService;

    @GetMapping("/list")
    @PreAuthorize("hasAuthority('system:operlog:list')")
    public Result<PageResult<SysOperLog>> list(OperLogQueryDTO query) {
        return Result.success(sysOperLogService.listLogs(query));
    }

    @DeleteMapping("/{ids}")
    @PreAuthorize("hasAuthority('system:operlog:remove')")
    @Log(title = "操作日志", businessType = BusinessType.DELETE)
    public Result<Void> remove(@PathVariable("ids") Long[] ids) {
        sysOperLogService.deleteLogByIds(ids);
        return Result.success();
    }

    @DeleteMapping("/clean")
    @PreAuthorize("hasAuthority('system:operlog:remove')")
    @Log(title = "操作日志", businessType = BusinessType.CLEAN)
    public Result<Void> clean() {
        sysOperLogService.cleanAllLogs();
        return Result.success();
    }
}
