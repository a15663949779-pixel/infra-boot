package com.example.system.controller;

import com.example.common.core.PageResult;
import com.example.system.domain.dto.DictTypeQueryDTO;
import com.example.common.annotation.Log;
import com.example.common.core.Result;
import com.example.common.enums.BusinessType;
import com.example.system.domain.entity.SysDictType;
import com.example.system.service.SysDictDataService;
import com.example.system.service.SysDictTypeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/system/dict/type")
@RequiredArgsConstructor
public class SysDictTypeController {

    private final SysDictTypeService dictTypeService;
    private final SysDictDataService dictDataService;

    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private java.util.List<com.example.common.security.ReferenceGuard> referenceGuards = java.util.List.of();

    @GetMapping("/list")
    @PreAuthorize("hasAuthority('system:dict:list')")
    public Result<PageResult<SysDictType>> list(DictTypeQueryDTO query) {
        return Result.success(dictTypeService.listPage(query));
    }

    @GetMapping("/{dictId}")
    @PreAuthorize("hasAuthority('system:dict:list')")
    public Result<SysDictType> detail(@PathVariable Long dictId) {
        return Result.success(dictTypeService.getById(dictId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:dict:add')")
    @Log(title = "字典类型", businessType = BusinessType.INSERT)
    public Result<Void> add(@RequestBody SysDictType dictType) {
        validate(dictType);
        if (dictTypeService.count(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysDictType>()
                .eq(SysDictType::getDictType, dictType.getDictType())) > 0)
            throw new com.example.common.exception.BusinessException("字典类型已存在");
        dictType.setDictId(null);
        dictType.setDeleted(0);
        dictType.setCreateTime(null);
        dictType.setUpdateTime(null);
        dictTypeService.save(dictType);
        dictDataService.clearDictCache(dictType.getDictType());
        return Result.success();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('system:dict:edit')")
    @Log(title = "字典类型", businessType = BusinessType.UPDATE)
    @org.springframework.transaction.annotation.Transactional(rollbackFor=Exception.class)
    public Result<Void> edit(@RequestBody SysDictType dictType) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        SysDictType old = dictTypeService.getById(dictType.getDictId());
        if (old == null) throw new com.example.common.exception.BusinessException(404, "字典类型不存在");
        validate(dictType);
        if(old!=null && ((!java.util.Objects.equals(old.getDictType(),dictType.getDictType()) && dictType.getDictType()!=null)
                || java.util.Objects.equals(dictType.getStatus(),0) || (dictType.getDeleted()!=null && dictType.getDeleted()!=0)))
            referenceGuards.forEach(g -> g.dictionary(old.getDictType(),null));
        if (!java.util.Objects.equals(old.getDictType(), dictType.getDictType())) {
            if (dictTypeService.count(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysDictType>()
                    .eq(SysDictType::getDictType, dictType.getDictType()).ne(SysDictType::getDictId, dictType.getDictId())) > 0)
                throw new com.example.common.exception.BusinessException("字典类型已存在");
            dictDataService.update(new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<com.example.system.domain.entity.SysDictData>()
                    .eq(com.example.system.domain.entity.SysDictData::getDictType, old.getDictType())
                    .set(com.example.system.domain.entity.SysDictData::getDictType, dictType.getDictType()));
        }
        dictType.setDeleted(null);
        dictType.setCreateTime(null);
        dictType.setUpdateTime(null);
        dictTypeService.updateById(dictType);
        dictDataService.clearDictCache(old.getDictType());
        dictDataService.clearDictCache(dictType.getDictType());
        return Result.success();
    }

    @DeleteMapping("/{dictIds}")
    @PreAuthorize("hasAuthority('system:dict:remove')")
    @Log(title = "字典类型", businessType = BusinessType.DELETE)
    @org.springframework.transaction.annotation.Transactional(rollbackFor=Exception.class)
    public Result<Void> remove(@PathVariable("dictIds") Long[] dictIds) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        var types = dictTypeService.listByIds(java.util.Arrays.asList(dictIds));
        types.forEach(type -> referenceGuards.forEach(g -> g.dictionary(type.getDictType(), null)));
        for (SysDictType type : types) {
            dictDataService.remove(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<com.example.system.domain.entity.SysDictData>()
                    .eq(com.example.system.domain.entity.SysDictData::getDictType, type.getDictType()));
            dictDataService.clearDictCache(type.getDictType());
        }
        dictTypeService.removeByIds(java.util.Arrays.asList(dictIds));
        return Result.success();
    }

    @DeleteMapping("/clearCache")
    @PreAuthorize("hasAuthority('system:dict:remove')")
    @Log(title = "字典类型", businessType = BusinessType.UPDATE)
    public Result<Void> clearCache() {
        dictDataService.clearAllCache();
        return Result.success();
    }

    private void validate(SysDictType type) {
        if (!org.springframework.util.StringUtils.hasText(type.getDictName()) || type.getDictName().length() > 100
                || type.getDictType() == null || !type.getDictType().matches("[a-zA-Z][a-zA-Z0-9_]{0,99}"))
            throw new com.example.common.exception.BusinessException("请填写有效的字典名称和类型编码（字母开头，仅字母、数字和下划线）");
        if (type.getStatus() == null) type.setStatus(1);
        if (type.getStatus() != 0 && type.getStatus() != 1)
            throw new com.example.common.exception.BusinessException("字典状态不正确");
    }
}
