package xyz.zhangxiuyan.manage.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.entity.dto.FileBindDTO;
import xyz.zhangxiuyan.manage.entity.dto.FileQueryDTO;
import xyz.zhangxiuyan.manage.entity.vo.FileInfoVO;
import xyz.zhangxiuyan.manage.entity.vo.FileUploadVO;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.service.FileService;
import com.baomidou.mybatisplus.core.metadata.IPage;

@Tag(name = "文件管理")
@RestController
@RequestMapping("/files")
public class FileController {

    @Resource
    private FileService fileService;

    @Operation(summary = "上传文件")
    @PostMapping("/upload")
    public BusinessResponse<FileUploadVO> upload(@RequestParam("file") MultipartFile file,
                                                 @RequestParam(value = "businessType", required = false) String businessType,
                                                 @RequestParam(value = "businessId", required = false) Long businessId) {
        LoginUser user = getCurrentUser();
        FileUploadVO vo = fileService.upload(file, user.getId(), businessType, businessId);
        return BusinessResponse.success(vo);
    }

    @Operation(summary = "下载文件")
    @GetMapping("/download/{fileId}")
    public void download(@PathVariable Long fileId, HttpServletRequest request, HttpServletResponse response) {
        LoginUser user = getCurrentUser();
        fileService.download(fileId, response, user.getId(), extractIp(request), request.getHeader("User-Agent"));
    }

    @Operation(summary = "预览文件")
    @GetMapping("/preview/{fileId}")
    public void preview(@PathVariable Long fileId,
                        HttpServletRequest request,
                        HttpServletResponse response) {
        fileService.preview(fileId, response,
                request.getHeader("Range"),
                request.getHeader("If-None-Match"));
    }

    @Operation(summary = "查询文件元数据")
    @GetMapping("/info/{fileId}")
    public BusinessResponse<FileInfoVO> info(@PathVariable Long fileId) {
        FileInfoVO vo = fileService.getInfo(fileId);
        return BusinessResponse.success(vo);
    }

    @Operation(summary = "绑定业务")
    @PostMapping("/bind")
    public BusinessResponse<Void> bind(@Valid @RequestBody FileBindDTO dto) {
        LoginUser user = getCurrentUser();
        fileService.bindBusiness(dto, user.getId());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "删除文件")
    @DeleteMapping("/{fileId}")
    public BusinessResponse<Void> delete(@PathVariable Long fileId) {
        LoginUser user = getCurrentUser();
        fileService.delete(fileId, user.getId());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "分页查询文件列表")
    @GetMapping("/list")
    public BusinessResponse<IPage<FileInfoVO>> list(FileQueryDTO query) {
        IPage<FileInfoVO> page = fileService.list(query);
        return BusinessResponse.success(page);
    }

    private LoginUser getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return (LoginUser) authentication.getPrincipal();
    }

    private String extractIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            int comma = xff.indexOf(',');
            return comma > 0 ? xff.substring(0, comma).trim() : xff.trim();
        }
        String real = request.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) {
            return real.trim();
        }
        return request.getRemoteAddr();
    }
}
