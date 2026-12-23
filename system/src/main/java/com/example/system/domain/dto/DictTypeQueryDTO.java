package com.example.system.domain.dto;

import com.example.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DictTypeQueryDTO extends PageQuery {
    private String dictName;
    private String dictType;
    private Integer status;
}
