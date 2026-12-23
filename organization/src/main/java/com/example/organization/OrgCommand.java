package com.example.organization;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.List;
@Data
public class OrgCommand {
 @Positive private Long id;
 @PositiveOrZero private Integer version;
 @PositiveOrZero private Long parentId=0L;
 @Positive private Long orgId;
 @Positive private Long userId;
 @Positive private Long postId;
 @Size(max=64) private String code;
 @Size(max=100) private String name;
 @Size(max=100) private String type;
 @NotNull @Min(0) @Max(1) private Integer status=1;
 @NotNull @Min(0) @Max(9999) private Integer sort=0;
 @Size(max=32) private String phone;
 @Email @Size(max=128) private String email;
 @Size(max=500) private String remark;
 private Boolean primary=false;
 @NotNull @Size(max=100) private List<@NotNull @Positive Long> roleIds=List.of();
}
