package com.example.system.domain.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;
import com.example.common.core.PageQuery;

@Data
@EqualsAndHashCode(callSuper = true)
public class CleanupLogQueryDTO extends PageQuery {

    private String cleanupType;

    private String cleanupMode;

    private Integer status;
}
