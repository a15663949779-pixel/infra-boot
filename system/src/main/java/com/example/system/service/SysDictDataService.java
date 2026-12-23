package com.example.system.service;

import com.example.common.core.PageResult;
import com.example.system.domain.dto.DictDataQueryDTO;
import com.baomidou.mybatisplus.extension.service.IService;
import com.example.system.domain.entity.SysDictData;

import java.util.List;

public interface SysDictDataService extends IService<SysDictData> {

    PageResult<SysDictData> listPage(DictDataQueryDTO query);

    List<SysDictData> selectDictDataByType(String dictType);

    void clearDictCache(String dictType);

    void clearAllCache();
}
