package com.example.organization;
import com.example.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import jakarta.validation.constraints.*;
@Data @EqualsAndHashCode(callSuper=true)
public class OrgQuery extends PageQuery {
 @PositiveOrZero private Long orgId;
 @Size(max=128) private String keyword;
 @Min(0) @Max(1) private Integer status;
 @Size(max=100) private String type;
 private Boolean includeDescendants = true;
}
