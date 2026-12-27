package xyz.zhangxiuyan.manage.service;

import java.io.InputStream;

/**
 * 文件存储抽象层。只关心字节流的存取,无业务逻辑。
 * 实现类当前为 {@code SeaweedFsFileStorageService},未来可替换为 MinIO/本地磁盘实现。
 */
public interface FileStorageService {

    /**
     * 存储文件到指定路径。
     *
     * @param path        存储路径,如 {@code /manage/avatar/2026-07-15/{uuid}.jpg}
     * @param stream      文件输入流
     * @param size        文件字节数
     * @param contentType MIME 类型
     * @return 完整存储路径(与入参 path 相同)
     */
    String store(String path, InputStream stream, long size, String contentType);

    /**
     * 获取文件输入流。调用方负责关闭流。
     */
    InputStream retrieve(String path);

    /**
     * 获取文件指定字节范围的输入流。调用方负责关闭流。
     * 实现应通过底层存储的 Range 支持直接拉取子区间,而非读取全量后裁剪。
     *
     * @param start 起始字节(包含),0-based
     * @param end   结束字节(包含),0-based
     */
    InputStream retrieveRange(String path, long start, long end);

    /**
     * 删除物理文件。文件不存在视为成功(幂等)。
     */
    void delete(String path);

    /**
     * 检查文件是否存在。
     */
    boolean exists(String path);
}
