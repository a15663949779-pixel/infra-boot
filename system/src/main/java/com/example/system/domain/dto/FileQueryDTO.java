package com.example.system.domain.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;
import com.example.common.core.PageQuery;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
public class FileQueryDTO extends PageQuery {

    private String originalName;

    private String businessType;

    private String fileExtension;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime beginTime;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;
}
