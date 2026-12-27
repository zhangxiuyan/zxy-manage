package xyz.zhangxiuyan.manage.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import org.springframework.web.bind.annotation.*;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.entity.dto.SysRouterDTO;
import xyz.zhangxiuyan.manage.entity.vo.SysRouterVO;
import xyz.zhangxiuyan.manage.service.SysRouterService;

import jakarta.annotation.Resource;
import java.util.List;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 * @author zxy
 * @since 2024-07-18
 */
@RestController
@RequestMapping("/sys/router")
public class SysRouterController {
    
    @Resource
    private SysRouterService sysRouterService;
    
    @GetMapping("/")
    public BusinessResponse<IPage<SysRouterVO>> queryRouterPage(SysRouterDTO sysRouterQuery) {
        return BusinessResponse.success(sysRouterService.queryRouterPage(sysRouterQuery));
    }

    @GetMapping("/list")
    public BusinessResponse<List<SysRouterVO>> queryRouterList(SysRouterDTO sysRouterQuery) {
        return BusinessResponse.success(sysRouterService.queryRouterList(sysRouterQuery));
    }

    @PostMapping("/create")
    public BusinessResponse<String> createRouter(@RequestBody SysRouterVO sysRouterVo) {
        sysRouterService.createRouter(sysRouterVo);
        return BusinessResponse.success("success");
    }

    @DeleteMapping("/{id}")
    public BusinessResponse<String> deleteRouter(@PathVariable("id") Long id) {
        sysRouterService.deleteRouter(id);
        return BusinessResponse.success("success");
    }

    @PutMapping("/{id}")
    public BusinessResponse<String> updateRouter(@PathVariable("id") Long id, @RequestBody SysRouterVO sysRouterVo) {
        sysRouterService.updateRouter(id, sysRouterVo);
        return BusinessResponse.success("success");
    }

    @GetMapping("/{id}")
    public BusinessResponse<SysRouterVO> queryRouter(@PathVariable("id") Long id) {
        return BusinessResponse.success(sysRouterService.queryRouter(id));
    }

}
