package com.example.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.system.domain.entity.SysDictData;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysDictDataMapper extends BaseMapper<SysDictData> {
    @org.apache.ibatis.annotations.Select("""
            select d.* from sys_dict_data d
            inner join sys_dict_type t on t.dict_type = d.dict_type
            where d.dict_type = #{dictType} and d.status = 1 and d.deleted = 0
              and t.status = 1 and t.deleted = 0
            order by d.dict_sort asc, d.dict_code asc
            """)
    java.util.List<SysDictData> selectEnabledByType(@org.apache.ibatis.annotations.Param("dictType") String dictType);
}
