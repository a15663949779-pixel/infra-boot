package com.example.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.common.core.PageResult;
import com.example.system.domain.dto.DictTypeQueryDTO;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.system.domain.entity.SysDictType;
import com.example.system.mapper.SysDictTypeMapper;
import com.example.system.service.SysDictTypeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class SysDictTypeServiceImpl extends ServiceImpl<SysDictTypeMapper, SysDictType> implements SysDictTypeService {

    @Override
    public PageResult<SysDictType> listPage(DictTypeQueryDTO query) {
        LambdaQueryWrapper<SysDictType> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(query.getDictName()), SysDictType::getDictName, query.getDictName())
               .like(StringUtils.hasText(query.getDictType()), SysDictType::getDictType, query.getDictType())
               .eq(query.getStatus() != null, SysDictType::getStatus, query.getStatus())
               .orderByDesc(SysDictType::getDictId);
        return PageResult.build(this.page(query.toPage(Map.of(
                "dictId", "dict_id", "dictName", "dict_name",
                "dictType", "dict_type", "createTime", "create_time")), wrapper));
    }
}
