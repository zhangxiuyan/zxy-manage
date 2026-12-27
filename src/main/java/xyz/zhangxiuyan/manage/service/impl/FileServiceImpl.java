package xyz.zhangxiuyan.manage.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import xyz.zhangxiuyan.manage.constants.FileConstants;
import xyz.zhangxiuyan.manage.entity.SysFile;
import xyz.zhangxiuyan.manage.entity.dto.FileBindDTO;
import xyz.zhangxiuyan.manage.entity.dto.FileQueryDTO;
import xyz.zhangxiuyan.manage.entity.vo.FileInfoVO;
import xyz.zhangxiuyan.manage.entity.vo.FileUploadVO;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.infra.file.FileMagicNumberDetector;
import xyz.zhangxiuyan.manage.infra.seaweedfs.SeaweedFsException;
import xyz.zhangxiuyan.manage.mapper.SysFileMapper;
import xyz.zhangxiuyan.manage.service.FileService;
import xyz.zhangxiuyan.manage.service.FileStorageService;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.UUID;
import java.util.regex.Pattern;

@Slf4j
@Service
public class FileServiceImpl implements FileService {

    private static final Pattern BUSINESS_TYPE_PATTERN = Pattern.compile(FileConstants.BUSINESS_TYPE_PATTERN);
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final SysFileMapper sysFileMapper;
    private final FileStorageService fileStorageService;
    private final AsyncDownloadLogger asyncDownloadLogger;

    public FileServiceImpl(SysFileMapper sysFileMapper,
                           FileStorageService fileStorageService,
                           AsyncDownloadLogger asyncDownloadLogger) {
        this.sysFileMapper = sysFileMapper;
        this.fileStorageService = fileStorageService;
        this.asyncDownloadLogger = asyncDownloadLogger;
    }

    @Override
    public FileUploadVO upload(MultipartFile file, Long userId, String businessType, Long businessId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("business.file.upload.failed", "文件上传失败");
        }
        validateBusinessType(businessType);
        validate(file);

        String md5 = computeMd5(file);
        String ext = extractExtension(file.getOriginalFilename());
        String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";

        SysFile existing = sysFileMapper.selectOne(new LambdaQueryWrapper<SysFile>()
                .eq(SysFile::getFileMd5, md5)
                .eq(SysFile::getDeleted, 0)
                .last("LIMIT 1"));

        boolean bound = businessType != null && businessId != null;
        int status = bound ? FileConstants.STATUS_BOUND : FileConstants.STATUS_PENDING;

        SysFile record;
        if (existing != null) {
            record = buildRecord(file.getOriginalFilename(), existing.getFilePath(),
                    existing.getFileSize(), md5, existing.getContentType(), ext,
                    userId, businessType, businessId, status);
        } else {
            String filePath = buildPath(businessType, ext);
            try (InputStream in = file.getInputStream()) {
                fileStorageService.store(filePath, in, file.getSize(), contentType);
            } catch (SeaweedFsException e) {
                log.error("SeaweedFS upload failed: path={}", filePath, e);
                throw new BusinessException("business.file.storage.error", "文件存储服务暂时不可用");
            } catch (IOException e) {
                log.error("Read upload stream failed", e);
                throw new BusinessException("business.file.upload.failed", "文件上传失败");
            }
            record = buildRecord(file.getOriginalFilename(), filePath, file.getSize(),
                    md5, contentType, ext, userId, businessType, businessId, status);
        }

        sysFileMapper.insert(record);
        return toUploadVO(record);
    }

    @Override
    public void download(Long fileId, HttpServletResponse response, Long userId, String ip, String ua) {
        SysFile file = sysFileMapper.selectById(fileId);
        if (file == null || file.getDeleted() == 1) {
            throw new BusinessException("business.file.not.found", "文件不存在");
        }

        asyncDownloadLogger.log(file.getId(), file.getFileName(), file.getFileMd5(),
                userId, ip, ua);

        streamFile(response, file, DispositionMode.ATTACHMENT, null, null);
    }

    @Override
    public void preview(Long fileId, HttpServletResponse response,
                        String rangeHeader, String ifNoneMatchHeader) {
        SysFile file = sysFileMapper.selectById(fileId);
        if (file == null || file.getDeleted() == 1) {
            throw new BusinessException("business.file.not.found", "文件不存在");
        }
        streamFile(response, file, DispositionMode.INLINE, rangeHeader, ifNoneMatchHeader);
    }

    @Override
    public FileInfoVO getInfo(Long fileId) {
        SysFile file = sysFileMapper.selectById(fileId);
        if (file == null || file.getDeleted() == 1) {
            throw new BusinessException("business.file.not.found", "文件不存在");
        }
        return toVO(file);
    }

    @Override
    public void bindBusiness(FileBindDTO dto, Long operatorId) {
        SysFile file = sysFileMapper.selectById(dto.fileId());
        if (file == null || file.getDeleted() == 1) {
            throw new BusinessException("business.file.not.found", "文件不存在");
        }
        if (file.getStatus() != null && file.getStatus() == FileConstants.STATUS_BOUND) {
            throw new BusinessException("business.file.bind.failed", "文件已绑定业务");
        }
        file.setBusinessType(dto.businessType());
        file.setBusinessId(dto.businessId());
        file.setStatus(FileConstants.STATUS_BOUND);
        file.setUpdateTime(LocalDateTime.now());
        sysFileMapper.updateById(file);
    }

    @Override
    public void delete(Long fileId, Long operatorId) {
        SysFile file = sysFileMapper.selectById(fileId);
        if (file == null || file.getDeleted() == 1) {
            throw new BusinessException("business.file.not.found", "文件不存在");
        }

        file.setDeleted(1);
        file.setUpdateTime(LocalDateTime.now());
        sysFileMapper.updateById(file);

        Long count = sysFileMapper.selectCount(new LambdaQueryWrapper<SysFile>()
                .eq(SysFile::getFilePath, file.getFilePath())
                .eq(SysFile::getDeleted, 0));
        if (count == null || count == 0) {
            try {
                fileStorageService.delete(file.getFilePath());
            } catch (SeaweedFsException e) {
                log.warn("Physical delete failed (will retry on next cleanup): path={}", file.getFilePath(), e);
            }
        }
    }

    @Override
    public IPage<FileInfoVO> list(FileQueryDTO query) {
        Page<SysFile> page = new Page<>(query.effectivePage(), query.effectiveSize());
        LambdaQueryWrapper<SysFile> wrapper = new LambdaQueryWrapper<SysFile>()
                .eq(SysFile::getDeleted, 0);
        if (query.businessType() != null) {
            wrapper.eq(SysFile::getBusinessType, query.businessType());
        }
        if (query.businessId() != null) {
            wrapper.eq(SysFile::getBusinessId, query.businessId());
        }
        if (query.uploadUserId() != null) {
            wrapper.eq(SysFile::getUploadUserId, query.uploadUserId());
        }
        wrapper.orderByDesc(SysFile::getCreateTime);

        Page<SysFile> result = sysFileMapper.selectPage(page, wrapper);

        Page<FileInfoVO> voPage = new Page<>();
        BeanUtils.copyProperties(result, voPage, "records");
        voPage.setRecords(result.getRecords().stream().map(this::toVO).toList());
        return voPage;
    }

    private void validate(MultipartFile file) {
        if (file.getSize() > FileConstants.MAX_FILE_SIZE) {
            throw new BusinessException("business.file.size.exceeded", "文件大小超过限制");
        }
        String ext = extractExtension(file.getOriginalFilename());
        if (ext.isEmpty() || !FileConstants.ALLOWED_EXTENSIONS.contains(ext.toLowerCase())) {
            throw new BusinessException("business.file.type.invalid", "文件类型不允许");
        }
        byte[] header = readHeader(file);
        if (!FileMagicNumberDetector.isConsistent(ext, header)) {
            throw new BusinessException("business.file.type.invalid", "文件类型不允许");
        }
    }

    private void validateBusinessType(String businessType) {
        if (businessType == null || businessType.isBlank()) {
            return;
        }
        if (!BUSINESS_TYPE_PATTERN.matcher(businessType).matches()) {
            throw new BusinessException("business.file.business.type.invalid", "业务类型格式无效");
        }
    }

    private byte[] readHeader(MultipartFile file) {
        byte[] header = new byte[FileMagicNumberDetector.headerSize()];
        try (InputStream in = file.getInputStream()) {
            int read = in.read(header);
            if (read < header.length) {
                header = Arrays.copyOf(header, Math.max(read, 0));
            }
        } catch (IOException e) {
            log.error("Read file header failed", e);
            throw new BusinessException("business.file.upload.failed", "文件上传失败");
        }
        return header;
    }

    private String computeMd5(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return DigestUtils.md5Hex(in);
        } catch (IOException e) {
            log.error("Compute MD5 failed", e);
            throw new BusinessException("business.file.upload.failed", "文件上传失败");
        }
    }

    private String buildPath(String businessType, String ext) {
        String type = (businessType == null || businessType.isBlank()) ? "default" : businessType;
        String date = LocalDate.now().format(DATE_FORMAT);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        return String.format("/manage/%s/%s/%s.%s", type, date, uuid, ext);
    }

    private SysFile buildRecord(String originalFilename, String filePath, Long fileSize,
                                String md5, String contentType, String ext,
                                Long userId, String businessType, Long businessId, int status) {
        SysFile record = new SysFile();
        record.setFileName(originalFilename);
        record.setFilePath(filePath);
        record.setFileSize(fileSize);
        record.setFileMd5(md5);
        record.setContentType(contentType);
        record.setFileExt(ext);
        record.setBusinessType(businessType);
        record.setBusinessId(businessId);
        record.setUploadUserId(userId);
        record.setStatus(status);
        record.setDeleted(0);
        return record;
    }

    private FileUploadVO toUploadVO(SysFile record) {
        return new FileUploadVO(
                String.valueOf(record.getId()),
                record.getFileName(),
                "/manage/files/download/" + record.getId(),
                "/manage/files/preview/" + record.getId(),
                record.getFileSize(),
                record.getFileMd5(),
                record.getContentType()
        );
    }

    private FileInfoVO toVO(SysFile record) {
        return new FileInfoVO(
                String.valueOf(record.getId()),
                record.getFileName(),
                record.getFileSize(),
                record.getFileMd5(),
                record.getContentType(),
                record.getFileExt(),
                record.getBusinessType(),
                record.getBusinessId(),
                record.getUploadUserId(),
                record.getCreateTime(),
                "/manage/files/download/" + record.getId(),
                "/manage/files/preview/" + record.getId()
        );
    }

    private enum DispositionMode { ATTACHMENT, INLINE }

    private String buildDisposition(String fileName, DispositionMode mode) {
        String safeName = sanitizeFilename(fileName);
        String encoded = URLEncoder.encode(fileName != null ? fileName : "file",
                StandardCharsets.UTF_8).replace("+", "%20");
        String disposition = mode == DispositionMode.ATTACHMENT ? "attachment" : "inline";
        return disposition + "; filename=\"" + safeName + "\"; filename*=UTF-8''" + encoded;
    }

    private void streamFile(HttpServletResponse response, SysFile file,
                            DispositionMode mode,
                            String rangeHeader, String ifNoneMatchHeader) {
        if (mode == DispositionMode.INLINE && "svg".equalsIgnoreCase(file.getFileExt())) {
            mode = DispositionMode.ATTACHMENT;
        }

        response.setContentType(file.getContentType() != null
                ? file.getContentType() : "application/octet-stream");
        response.setHeader("Content-Disposition",
                buildDisposition(file.getFileName(), mode));

        if (mode == DispositionMode.INLINE) {
            String etag = "\"" + file.getFileMd5() + "\"";
            response.setHeader("ETag", etag);
            response.setHeader("Cache-Control", "private, max-age=3600, must-revalidate");
            response.setHeader("Accept-Ranges", "bytes");

            if (etag.equals(ifNoneMatchHeader)) {
                response.setStatus(HttpServletResponse.SC_NOT_MODIFIED);
                return;
            }

            if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                streamRange(response, file, rangeHeader);
                return;
            }
        }

        response.setStatus(HttpServletResponse.SC_OK);
        if (file.getFileSize() != null) {
            response.setContentLengthLong(file.getFileSize());
        }
        try (InputStream in = fileStorageService.retrieve(file.getFilePath());
             OutputStream out = response.getOutputStream()) {
            in.transferTo(out);
            out.flush();
        } catch (SeaweedFsException e) {
            log.error("SeaweedFS retrieve failed: path={}", file.getFilePath(), e);
            throw new BusinessException("business.file.storage.error", "文件存储服务暂时不可用");
        } catch (IOException e) {
            log.error("Stream file failed: fileId={}", file.getId(), e);
        }
    }

    private void streamRange(HttpServletResponse response, SysFile file, String rangeHeader) {
        long total = file.getFileSize() != null ? file.getFileSize() : -1L;
        if (total < 0) {
            response.setStatus(HttpServletResponse.SC_REQUESTED_RANGE_NOT_SATISFIABLE);
            return;
        }

        String spec = rangeHeader.substring("bytes=".length()).trim();
        if (spec.contains(",")) {
            response.setHeader("Content-Range", "bytes */" + total);
            response.setStatus(HttpServletResponse.SC_REQUESTED_RANGE_NOT_SATISFIABLE);
            return;
        }

        int dash = spec.indexOf('-');
        if (dash < 0) {
            response.setHeader("Content-Range", "bytes */" + total);
            response.setStatus(HttpServletResponse.SC_REQUESTED_RANGE_NOT_SATISFIABLE);
            return;
        }

        long start;
        long end;
        try {
            String s = spec.substring(0, dash);
            String e = spec.substring(dash + 1);
            if (s.isEmpty()) {
                long suffix = Long.parseLong(e);
                if (suffix <= 0 || suffix > total) {
                    suffix = total;
                }
                start = total - suffix;
                end = total - 1;
            } else if (e.isEmpty()) {
                start = Long.parseLong(s);
                end = total - 1;
            } else {
                start = Long.parseLong(s);
                end = Long.parseLong(e);
            }
        } catch (NumberFormatException ex) {
            response.setHeader("Content-Range", "bytes */" + total);
            response.setStatus(HttpServletResponse.SC_REQUESTED_RANGE_NOT_SATISFIABLE);
            return;
        }

        if (start < 0 || end >= total || start > end) {
            response.setHeader("Content-Range", "bytes */" + total);
            response.setStatus(HttpServletResponse.SC_REQUESTED_RANGE_NOT_SATISFIABLE);
            return;
        }

        response.setStatus(HttpServletResponse.SC_PARTIAL_CONTENT);
        response.setContentLengthLong(end - start + 1);
        response.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + total);

        try (InputStream in = fileStorageService.retrieveRange(file.getFilePath(), start, end);
             OutputStream out = response.getOutputStream()) {
            in.transferTo(out);
            out.flush();
        } catch (SeaweedFsException e) {
            log.error("SeaweedFS retrieveRange failed: path={}", file.getFilePath(), e);
            throw new BusinessException("business.file.storage.error", "文件存储服务暂时不可用");
        } catch (IOException e) {
            log.error("Stream range failed: fileId={}, range={}", file.getId(), rangeHeader, e);
        }
    }

    private String sanitizeFilename(String name) {
        if (name == null) {
            return "file";
        }
        return name.replaceAll("[\\r\\n\\t\"]", "_");
    }

    private String extractExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf('.') + 1);
    }
}
