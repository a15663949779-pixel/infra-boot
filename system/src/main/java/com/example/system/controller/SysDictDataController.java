package com.example.system.controller;

import com.example.common.core.PageResult;
import com.example.system.domain.dto.DictDataQueryDTO;
import jakarta.validation.Valid;
import com.example.common.annotation.Log;
import com.example.common.core.Result;
import com.example.common.enums.BusinessType;
import com.example.system.domain.entity.SysDictData;
import com.example.system.service.SysDictDataService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/system/dict/data")
@RequiredArgsConstructor
public class SysDictDataController {

    private final SysDictDataService dictDataService;

    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private java.util.List<com.example.common.security.ReferenceGuard> referenceGuards = java.util.List.of();
    @org.springframework.beans.factory.annotation.Autowired
    private com.example.system.service.SysDictTypeService dictTypeService;

    @GetMapping("/list")
    @PreAuthorize("hasAuthority('system:dict:list')")
    public Result<PageResult<SysDictData>> list(@Valid DictDataQueryDTO query) {
        return Result.success(dictDataService.listPage(query));
    }

    @GetMapping("/type/{dictType}")
    public Result<List<SysDictData>> getByType(@PathVariable String dictType) {
        return Result.success(dictDataService.selectDictDataByType(dictType));
    }

    @GetMapping("/{dictCode}")
    @PreAuthorize("hasAuthority('system:dict:list')")
    public Result<SysDictData> detail(@PathVariable Long dictCode) {
        return Result.success(dictDataService.getById(dictCode));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:dict:add')")
    @Log(title = "字典数据", businessType = BusinessType.INSERT)
    @org.springframework.transaction.annotation.Transactional(rollbackFor=Exception.class)
    public Result<Void> add(@RequestBody SysDictData dictData) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        validate(dictData);
        dictData.setDictCode(null);
        dictData.setDeleted(0);
        dictData.setCreateTime(null);
        dictData.setUpdateTime(null);
        dictDataService.save(dictData);
        dictDataService.clearDictCache(dictData.getDictType());
        return Result.success();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('system:dict:edit')")
    @Log(title = "字典数据", businessType = BusinessType.UPDATE)
    @org.springframework.transaction.annotation.Transactional(rollbackFor=Exception.class)
    public Result<Void> edit(@RequestBody SysDictData dictData) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        SysDictData old = dictDataService.getById(dictData.getDictCode());
        if (old == null) throw new com.example.common.exception.BusinessException(404, "字典数据不存在");
        validate(dictData);
        if(old!=null && ((!java.util.Objects.equals(old.getDictType(),dictData.getDictType()) && dictData.getDictType()!=null)
                || (!java.util.Objects.equals(old.getDictValue(),dictData.getDictValue()) && dictData.getDictValue()!=null)
                || java.util.Objects.equals(dictData.getStatus(),0) || (dictData.getDeleted()!=null && dictData.getDeleted()!=0)))
            referenceGuards.forEach(g -> g.dictionary(old.getDictType(),old.getDictValue()));
        dictData.setDeleted(null);
        dictData.setCreateTime(null);
        dictData.setUpdateTime(null);
        dictDataService.updateById(dictData);
        if(old!=null)dictDataService.clearDictCache(old.getDictType());
        dictDataService.clearDictCache(dictData.getDictType());
        return Result.success();
    }

    @DeleteMapping("/{dictCodes}")
    @PreAuthorize("hasAuthority('system:dict:remove')")
    @Log(title = "字典数据", businessType = BusinessType.DELETE)
    @org.springframework.transaction.annotation.Transactional(rollbackFor=Exception.class)
    public Result<Void> remove(@PathVariable("dictCodes") Long[] dictCodes) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        var data = dictDataService.listByIds(java.util.Arrays.asList(dictCodes));
        data.forEach(item -> referenceGuards.forEach(g -> g.dictionary(item.getDictType(), item.getDictValue())));
        data.stream().map(SysDictData::getDictType).distinct().forEach(dictDataService::clearDictCache);
        dictDataService.removeByIds(java.util.Arrays.asList(dictCodes));
        return Result.success();
    }

    private void validate(SysDictData data) {
        if (!org.springframework.util.StringUtils.hasText(data.getDictLabel()) || data.getDictLabel().length() > 100
                || !org.springframework.util.StringUtils.hasText(data.getDictValue()) || data.getDictValue().length() > 100
                || !org.springframework.util.StringUtils.hasText(data.getDictType()))
            throw new com.example.common.exception.BusinessException("请填写字典标签、值和所属类型");
        if (dictTypeService.count(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<com.example.system.domain.entity.SysDictType>()
                .eq(com.example.system.domain.entity.SysDictType::getDictType, data.getDictType())) == 0)
            throw new com.example.common.exception.BusinessException("所属字典类型不存在");
        if (data.getStatus() == null) data.setStatus(1);
        if (data.getStatus() != 0 && data.getStatus() != 1)
            throw new com.example.common.exception.BusinessException("字典状态不正确");
    }
}
