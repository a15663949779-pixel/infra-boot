package com.example.system.service;

import com.example.common.core.PageResult;
import com.example.system.domain.dto.DictTypeQueryDTO;
import com.baomidou.mybatisplus.extension.service.IService;
import com.example.system.domain.entity.SysDictType;

public interface SysDictTypeService extends IService<SysDictType> {

    PageResult<SysDictType> listPage(DictTypeQueryDTO query);
}
