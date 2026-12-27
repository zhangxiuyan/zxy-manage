package xyz.zhangxiuyan.manage.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.infra.seaweedfs.SeaweedFsClient;
import xyz.zhangxiuyan.manage.infra.seaweedfs.SeaweedFsException;
import xyz.zhangxiuyan.manage.service.FileStorageService;

import java.io.InputStream;

/**
 * 基于 SeaweedFS Filer 的文件存储实现。透传到 {@link SeaweedFsClient}。
 */
@Slf4j
@Service
public class SeaweedFsFileStorageService implements FileStorageService {

    private final SeaweedFsClient seaweedFsClient;

    public SeaweedFsFileStorageService(SeaweedFsClient seaweedFsClient) {
        this.seaweedFsClient = seaweedFsClient;
    }

    @Override
    public String store(String path, InputStream stream, long size, String contentType) {
        try {
            seaweedFsClient.upload(path, stream, size, contentType);
            return path;
        } catch (SeaweedFsException e) {
            throw e;
        }
    }

    @Override
    public InputStream retrieve(String path) {
        return seaweedFsClient.download(path);
    }

    @Override
    public InputStream retrieveRange(String path, long start, long end) {
        return seaweedFsClient.downloadRange(path, start, end);
    }

    @Override
    public void delete(String path) {
        seaweedFsClient.delete(path);
    }

    @Override
    public boolean exists(String path) {
        return seaweedFsClient.exists(path);
    }
}
