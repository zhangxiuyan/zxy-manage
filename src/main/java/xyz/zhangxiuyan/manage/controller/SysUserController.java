package xyz.zhangxiuyan.manage.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.entity.SysUser;
import xyz.zhangxiuyan.manage.entity.dto.RegisterRequestDTO;
import xyz.zhangxiuyan.manage.entity.vo.UserResponseVO;
import xyz.zhangxiuyan.manage.entity.dto.UserUpdateRequestDTO;
import xyz.zhangxiuyan.manage.entity.vo.SysUserVO;
import xyz.zhangxiuyan.manage.service.SysUserService;
import java.util.HashMap;
import java.util.Map;

/**
 * <p>
 * 系统模块-用户管理 前端控制器
 * </p>
 *
 * @author zxy
 * @since 2023-06-12
 */
@Tag(name = "系统模块-用户管理")
@RestController
@RequestMapping("/sys/user")
public class SysUserController {

    @Resource
    private SysUserService sysUserService;

    @Operation(summary = "用户注册")
    @PostMapping("/register")
    public BusinessResponse<Map<String, Long>> register(@Valid @RequestBody RegisterRequestDTO request) {
        Long userId = sysUserService.register(request);
        Map<String, Long> data = new HashMap<>();
        data.put("userId", userId);
        return BusinessResponse.success(data);
    }

    @Operation(summary = "新增用户")
    @PostMapping("/create")
    public BusinessResponse<String> create(@RequestBody SysUser sysUser) {
        sysUserService.create(sysUser);
        return BusinessResponse.success("success");
    }

    @Operation(summary = "获取当前用户信息")
    @GetMapping("/info")
    public BusinessResponse<UserResponseVO> queryUserInfo(HttpServletRequest request) {
        // Reuse existing token-based user info retrieval
        SysUserVO vo = sysUserService.queryUserInfo(request);
        // Convert VO to Response VO
        UserResponseVO response = new UserResponseVO();
        response.setId(vo.getId());
        response.setUserCode(vo.getUserCode());
        response.setNickname(vo.getNickname());
        response.setAvatar(vo.getAvatar());
        // Note: email/mobile not in VO, would need to query by id for full info
        return BusinessResponse.success(response);
    }

    @Operation(summary = "更新用户信息")
    @PutMapping("/update")
    public BusinessResponse<Void> updateUserInfo(
            @Valid @RequestBody UserUpdateRequestDTO request,
            HttpServletRequest httpRequest) {
        // Extract userId from token (reuse existing logic)
        SysUserVO vo = sysUserService.queryUserInfo(httpRequest);
        sysUserService.updateUserInfo(request, vo.getId());
        return BusinessResponse.success(null);
    }

}
