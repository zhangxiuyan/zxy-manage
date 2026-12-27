package xyz.zhangxiuyan.manage.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.entity.dto.SysBookmarkDTO;
import xyz.zhangxiuyan.manage.entity.dto.SysBookmarkMoveDTO;
import xyz.zhangxiuyan.manage.entity.vo.SysBookmarkVO;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.service.SysBookmarkService;

import java.util.List;

@Tag(name = "系统模块-网址收藏夹")
@RestController
@RequestMapping("/sys/bookmark")
public class SysBookmarkController {

    @Resource
    private SysBookmarkService sysBookmarkService;

    @Operation(summary = "分页查询书签")
    @GetMapping("/")
    public BusinessResponse<IPage<SysBookmarkVO>> queryBookmarkPage(SysBookmarkDTO dto) {
        Long userId = getCurrentUserId();
        return BusinessResponse.success(sysBookmarkService.queryBookmarkPage(dto, userId));
    }

    @Operation(summary = "查询书签树")
    @GetMapping("/tree")
    public BusinessResponse<List<SysBookmarkVO>> queryBookmarkTree() {
        Long userId = getCurrentUserId();
        return BusinessResponse.success(sysBookmarkService.queryBookmarkTree(userId));
    }

    @Operation(summary = "创建书签/文件夹")
    @PostMapping("/create")
    public BusinessResponse<String> createBookmark(@RequestBody SysBookmarkVO vo) {
        Long userId = getCurrentUserId();
        sysBookmarkService.createBookmark(vo, userId);
        return BusinessResponse.success("success");
    }

    @Operation(summary = "更新书签/文件夹")
    @PutMapping("/{id}")
    public BusinessResponse<String> updateBookmark(@PathVariable("id") Long id,
                                                    @RequestBody SysBookmarkVO vo) {
        Long userId = getCurrentUserId();
        sysBookmarkService.updateBookmark(id, vo, userId);
        return BusinessResponse.success("success");
    }

    @Operation(summary = "删除书签/文件夹")
    @DeleteMapping("/{id}")
    public BusinessResponse<String> deleteBookmark(@PathVariable("id") Long id) {
        Long userId = getCurrentUserId();
        sysBookmarkService.deleteBookmark(id, userId);
        return BusinessResponse.success("success");
    }

    @Operation(summary = "移动书签/文件夹")
    @PutMapping("/{id}/move")
    public BusinessResponse<String> moveBookmark(@PathVariable("id") Long id,
                                                  @RequestBody SysBookmarkMoveDTO dto) {
        Long userId = getCurrentUserId();
        sysBookmarkService.moveBookmark(id, dto, userId);
        return BusinessResponse.success("success");
    }

    private Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        LoginUser loginUser = (LoginUser) authentication.getPrincipal();
        return loginUser.getId();
    }
}
