package com.example.organization;
import com.example.common.core.Result;
import com.example.common.core.PageResult;
import com.example.common.annotation.Log;
import com.example.common.enums.BusinessType;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import lombok.RequiredArgsConstructor;
import java.util.*;
@RestController @RequestMapping("/system/org") @RequiredArgsConstructor
public class OrganizationController {
 private final OrganizationService service;
 @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class)
 public Result<Void> duplicate(){return Result.fail(400,"编码或任职关系已存在，请勿重复添加");}
 @GetMapping("/tree") @PreAuthorize("isAuthenticated()")
 public Result<List<Map<String,Object>>> tree(){return Result.success(service.tree());}
 @GetMapping("/post-options") @PreAuthorize("hasAnyAuthority('system:org:member:add','system:org:member:edit')")
 public Result<PageResult<Map<String,Object>>> postOptions(@Valid OrgQuery q){return Result.success(service.list("post",q));}
 @GetMapping("/roles") @PreAuthorize("hasAnyAuthority('system:org:post:add','system:org:post:edit')")
 public Result<List<Map<String,Object>>> roles(){return Result.success(service.rolesOptions());}
 @GetMapping("/users") @PreAuthorize("hasAnyAuthority('system:org:member:add','system:org:member:edit')")
 public Result<PageResult<Map<String,Object>>> users(@Valid OrgQuery q){return Result.success(service.userOptions(q));}
 @GetMapping("") @PreAuthorize("hasAuthority('system:org:list')")
 public Result<PageResult<Map<String,Object>>> orgList(@Valid OrgQuery q){return Result.success(service.list("org",q));}
 @PostMapping("") @PreAuthorize("hasAuthority('system:org:add')") @Log(title="机构org",businessType=BusinessType.INSERT)
 public Result<Long> orgCreate(@Valid @RequestBody OrgCommand c){c.setId(null);return Result.success(service.saveOrg(c));}
 @PutMapping("") @PreAuthorize("hasAuthority('system:org:edit')") @Log(title="机构org",businessType=BusinessType.UPDATE)
 public Result<Long> orgUpdate(@Valid @RequestBody OrgCommand c){if(c.getId()==null)throw new com.example.common.exception.BusinessException("缺少记录ID");return Result.success(service.saveOrg(c));}
 @DeleteMapping("/{id}") @PreAuthorize("hasAuthority('system:org:remove')") @Log(title="机构org",businessType=BusinessType.DELETE)
 public Result<Void> orgRemove(@PathVariable long id,@RequestParam int version){service.remove("org",id,version);return Result.success();}
 @GetMapping("/posts") @PreAuthorize("hasAuthority('system:org:post:list')")
 public Result<PageResult<Map<String,Object>>> postList(@Valid OrgQuery q){return Result.success(service.list("post",q));}
 @PostMapping("/posts") @PreAuthorize("hasAuthority('system:org:post:add')") @Log(title="机构post",businessType=BusinessType.INSERT)
 public Result<Long> postCreate(@Valid @RequestBody OrgCommand c){c.setId(null);return Result.success(service.savePost(c));}
 @PutMapping("/posts") @PreAuthorize("hasAuthority('system:org:post:edit')") @Log(title="机构post",businessType=BusinessType.UPDATE)
 public Result<Long> postUpdate(@Valid @RequestBody OrgCommand c){if(c.getId()==null)throw new com.example.common.exception.BusinessException("缺少记录ID");return Result.success(service.savePost(c));}
 @DeleteMapping("/posts/{id}") @PreAuthorize("hasAuthority('system:org:post:remove')") @Log(title="机构post",businessType=BusinessType.DELETE)
 public Result<Void> postRemove(@PathVariable long id,@RequestParam int version){service.remove("post",id,version);return Result.success();}
 @GetMapping("/members") @PreAuthorize("hasAuthority('system:org:member:list')")
 public Result<PageResult<Map<String,Object>>> memberList(@Valid OrgQuery q){return Result.success(service.list("member",q));}
 @PostMapping("/members") @PreAuthorize("hasAuthority('system:org:member:add')") @Log(title="机构member",businessType=BusinessType.INSERT)
 public Result<Long> memberCreate(@Valid @RequestBody OrgCommand c){c.setId(null);return Result.success(service.saveMember(c));}
 @PutMapping("/members") @PreAuthorize("hasAuthority('system:org:member:edit')") @Log(title="机构member",businessType=BusinessType.UPDATE)
 public Result<Long> memberUpdate(@Valid @RequestBody OrgCommand c){if(c.getId()==null)throw new com.example.common.exception.BusinessException("缺少记录ID");return Result.success(service.saveMember(c));}
 @DeleteMapping("/members/{id}") @PreAuthorize("hasAuthority('system:org:member:remove')") @Log(title="机构member",businessType=BusinessType.DELETE)
 public Result<Void> memberRemove(@PathVariable long id,@RequestParam int version){service.remove("member",id,version);return Result.success();}
}
