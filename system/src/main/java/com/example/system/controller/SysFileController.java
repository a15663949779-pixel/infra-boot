package com.example.system.controller;

import com.example.common.core.PageResult;
import com.example.common.annotation.Log;
import com.example.common.core.Result;
import com.example.common.enums.BusinessType;
import com.example.system.domain.dto.CleanupLogQueryDTO;
import com.example.system.domain.dto.FileQueryDTO;
import com.example.system.domain.vo.FileUploadVO;
import com.example.system.domain.vo.SysFileCleanupLogVO;
import com.example.system.domain.vo.SysFileVO;
import com.example.system.service.FileCleanupService;
import com.example.system.service.SysFileService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;

import jakarta.servlet.http.HttpServletResponse;
import java.util.List;

@RestController
@RequestMapping("/system/file")
public class SysFileController {

    private final SysFileService sysFileService;
    private final FileCleanupService fileCleanupService;

    public SysFileController(SysFileService sysFileService, FileCleanupService fileCleanupService) {
        this.sysFileService = sysFileService;
        this.fileCleanupService = fileCleanupService;
    }

    @PostMapping("/upload")
    @PreAuthorize("@ss.hasPermi('system:file:upload') or #businessType == 'avatar'")
    public Result<FileUploadVO> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "businessType", defaultValue = "default") String businessType) {
        FileUploadVO vo = sysFileService.upload(file, businessType);
        return Result.success(vo);
    }

    @PostMapping("/upload/batch")
    @PreAuthorize("@ss.hasPermi('system:file:upload')")
    public Result<List<FileUploadVO>> uploadBatch(
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam(value = "businessType", defaultValue = "default") String businessType) {
        List<FileUploadVO> voList = sysFileService.uploadBatch(files, businessType);
        return Result.success(voList);
    }

    @GetMapping("/download/{fileId}")
    public void download(
            @PathVariable("fileId") Long fileId,
            HttpServletResponse response) {
        sysFileService.download(fileId, response);
    }

    @DeleteMapping("/{fileIds}")
    @Log(title = "文件管理", businessType = BusinessType.DELETE)
    public Result<Void> deleteByIds(@PathVariable("fileIds") List<Long> fileIds) {
        sysFileService.deleteByIds(fileIds);
        return Result.success();
    }

    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('system:file:list')")
    public Result<PageResult<SysFileVO>> list(FileQueryDTO queryDTO) {
        return Result.success(sysFileService.list(queryDTO));
    }

    @GetMapping("/{fileId}")
    public Result<SysFileVO> getDetail(@PathVariable("fileId") Long fileId) {
        SysFileVO vo = sysFileService.getDetail(fileId);
        return Result.success(vo);
    }

    @PostMapping("/cleanup/timeout")
    @PreAuthorize("@ss.hasPermi('system:file:cleanup')")
    @Log(title = "上传超时清理", businessType = BusinessType.CLEAN)
    public Result<Void> manualCleanupTimeout() {
        fileCleanupService.cleanupUploadingTimeout("MANUAL");
        return Result.success();
    }

    @PostMapping("/cleanup/orphan")
    @PreAuthorize("@ss.hasPermi('system:file:cleanup')")
    @Log(title = "孤儿文件清理", businessType = BusinessType.CLEAN)
    public Result<Void> manualCleanupOrphan() {
        fileCleanupService.cleanupOrphanFiles("MANUAL");
        return Result.success();
    }

    @GetMapping("/cleanup/logs")
    @PreAuthorize("@ss.hasPermi('system:file:cleanup')")
    public Result<PageResult<SysFileCleanupLogVO>> cleanupLogs(CleanupLogQueryDTO queryDTO) {
        return Result.success(fileCleanupService.listCleanupLogs(queryDTO));
    }
}
