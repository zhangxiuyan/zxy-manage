package xyz.zhangxiuyan.manage.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MultipartFile;
import xyz.zhangxiuyan.manage.entity.dto.FileBindDTO;
import xyz.zhangxiuyan.manage.entity.dto.FileQueryDTO;
import xyz.zhangxiuyan.manage.entity.vo.FileInfoVO;
import xyz.zhangxiuyan.manage.entity.vo.FileUploadVO;

/**
 * 文件业务服务。负责 MD5 秒传、引用计数、下载审计、孤儿状态管理。
 */
public interface FileService {

    /**
     * 上传文件。若 MD5 命中已存在记录,复用物理文件(秒传)。
     */
    FileUploadVO upload(MultipartFile file, Long userId, String businessType, Long businessId);

    /**
     * 下载文件。流式透传 SeaweedFS 响应,异步写下载日志。
     */
    void download(Long fileId, HttpServletResponse response, Long userId, String ip, String ua);

    /**
     * 预览文件。inline 输出,支持 Range 与 ETag。不记审计日志。
     *
     * @param rangeHeader       客户端 Range 头(可为 null)
     * @param ifNoneMatchHeader 客户端 If-None-Match 头(可为 null)
     */
    void preview(Long fileId, HttpServletResponse response,
                 String rangeHeader, String ifNoneMatchHeader);

    /**
     * 查询文件元数据。
     */
    FileInfoVO getInfo(Long fileId);

    /**
     * 绑定业务(pending -> bound)。
     */
    void bindBusiness(FileBindDTO dto, Long operatorId);

    /**
     * 删除文件(软删除)。若无其他引用,删除物理文件。
     */
    void delete(Long fileId, Long operatorId);

    /**
     * 分页查询文件列表。
     */
    IPage<FileInfoVO> list(FileQueryDTO query);
}
