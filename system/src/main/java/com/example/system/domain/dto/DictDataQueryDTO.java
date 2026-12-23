package com.example.system.domain.dto;

import com.example.common.core.PageQuery;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DictDataQueryDTO extends PageQuery {
    @NotBlank(message = "字典类型不能为空")
    private String dictType;
    private String dictLabel;
    private Integer status;
}
