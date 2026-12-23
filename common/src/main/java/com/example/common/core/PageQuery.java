package com.example.common.core;

import com.example.common.exception.BusinessException;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.Data;
import org.springframework.util.StringUtils;

import java.io.Serializable;
import java.util.Map;

@Data
public class PageQuery implements Serializable {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    private String orderBy;

    private Boolean isAsc = false;

    public <T> Page<T> toPage() {
        return toPage(Map.of());
    }

    /** Sort keys must be mapped to fixed database columns by the calling service. */
    public <T> Page<T> toPage(Map<String, String> allowedSorts) {
        int current = (pageNum == null || pageNum < 1) ? 1 : pageNum;
        int size = (pageSize == null || pageSize < 1) ? 10 : pageSize;

        if (size > 100) {
            size = 100;
        }

        Page<T> page = new Page<>(current, size);

        if (StringUtils.hasText(orderBy)) {
            String column = allowedSorts.get(orderBy.trim());
            if (column == null) {
                throw new BusinessException(400, "不支持的排序字段");
            }
            page.addOrder(Boolean.TRUE.equals(isAsc) ? OrderItem.asc(column) : OrderItem.desc(column));
        }

        return page;
    }

}
