package xyz.zhangxiuyan.manage.reader.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.infra.seaweedfs.SeaweedFsException;
import xyz.zhangxiuyan.manage.reader.constants.ReaderConstants;
import xyz.zhangxiuyan.manage.reader.entity.BookAsset;
import xyz.zhangxiuyan.manage.reader.entity.LibraryBook;
import xyz.zhangxiuyan.manage.reader.entity.OnlineBook;
import xyz.zhangxiuyan.manage.reader.entity.OnlineChapter;
import xyz.zhangxiuyan.manage.reader.entity.ReadingBookmark;
import xyz.zhangxiuyan.manage.reader.entity.ReadingProgress;
import xyz.zhangxiuyan.manage.reader.entity.SourceBookMapping;
import xyz.zhangxiuyan.manage.reader.entity.dto.LibraryBookQueryDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.LibraryBookUpdateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.LibraryBookVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.mapper.BookAssetMapper;
import xyz.zhangxiuyan.manage.reader.mapper.LibraryBookMapper;
import xyz.zhangxiuyan.manage.reader.mapper.OnlineBookMapper;
import xyz.zhangxiuyan.manage.reader.mapper.OnlineChapterMapper;
import xyz.zhangxiuyan.manage.reader.mapper.ReadingBookmarkMapper;
import xyz.zhangxiuyan.manage.reader.mapper.ReadingProgressMapper;
import xyz.zhangxiuyan.manage.reader.mapper.SourceBookMappingMapper;
import xyz.zhangxiuyan.manage.reader.service.LibraryBookService;
import xyz.zhangxiuyan.manage.reader.service.SourceCacheService;
import xyz.zhangxiuyan.manage.reader.util.BookFileValidator;
import xyz.zhangxiuyan.manage.reader.util.EpubMetadataExtractor;
import xyz.zhangxiuyan.manage.service.FileStorageService;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LibraryBookServiceImpl implements LibraryBookService {

    private static final DateTimeFormatter DATE_DIR = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final LibraryBookMapper bookMapper;
    private final BookAssetMapper assetMapper;
    private final ReadingProgressMapper progressMapper;
    private final ReadingBookmarkMapper bookmarkMapper;
    private final FileStorageService fileStorageService;
    private final OnlineBookMapper onlineBookMapper;
    private final SourceBookMappingMapper mappingMapper;
    private final OnlineChapterMapper onlineChapterMapper;
    private final SourceCacheService sourceCacheService;

    @Override
    @Transactional
    public LibraryBookVO upload(MultipartFile file, Long userId) {
        String ext = BookFileValidator.validate(file);
        String format = BookFileValidator.formatOf(ext);
        String mimeType = BookFileValidator.mimeTypeOf(ext);
        String originalFilename = sanitizeFileName(file.getOriginalFilename(), ext);
        String checksum = md5Hex(file);

        EpubMetadataExtractor.EpubMetadata metadata = "epub".equals(ext)
                ? EpubMetadataExtractor.extract(file)
                : EpubMetadataExtractor.EpubMetadata.empty();
        String title = metadata.title() != null
                ? metadata.title()
                : BookFileValidator.titleFromFilename(file.getOriginalFilename());
        String author = metadata.author();

        List<String> storedKeys = new ArrayList<>();
        try {
            String originalKey = buildStorageKey(userId, ext, false);
            try (InputStream in = file.getInputStream()) {
                fileStorageService.store(originalKey, in, file.getSize(), mimeType);
            }
            storedKeys.add(originalKey);

            String coverKey = null;
            String coverMime = null;
            String coverFileName = null;
            long coverSize = 0;
            String coverChecksum = null;
            if (metadata.coverBytes() != null && metadata.coverBytes().length > 0) {
                coverMime = metadata.coverMimeType() != null ? metadata.coverMimeType() : "image/jpeg";
                String coverExt = extensionForMime(coverMime);
                coverKey = buildStorageKey(userId, coverExt, true);
                coverSize = metadata.coverBytes().length;
                try (InputStream coverIn = new ByteArrayInputStream(metadata.coverBytes())) {
                    fileStorageService.store(coverKey, coverIn, coverSize, coverMime);
                }
                storedKeys.add(coverKey);
                coverFileName = metadata.coverFileName() != null
                        ? metadata.coverFileName() : "cover." + coverExt;
                coverChecksum = DigestUtils.md5Hex(metadata.coverBytes());
            }

            LibraryBook book = new LibraryBook();
            book.setOwnerId(userId);
            book.setFormat(format);
            book.setTitle(title);
            book.setAuthor(author);
            book.setFileSize(file.getSize());
            book.setDeleted(ReaderConstants.NOT_DELETED);
            bookMapper.insert(book);

            BookAsset original = buildAsset(book.getId(), ReaderConstants.ASSET_ORIGINAL, originalFilename,
                    originalKey, mimeType, file.getSize(), checksum);
            assetMapper.insert(original);
            if (coverKey != null) {
                BookAsset cover = buildAsset(book.getId(), ReaderConstants.ASSET_COVER, coverFileName,
                        coverKey, coverMime, coverSize, coverChecksum);
                assetMapper.insert(cover);
            }
            return toVO(book, coverKey != null, null);
        } catch (IOException e) {
            cleanupStored(storedKeys);
            log.error("Read uploaded book failed: userId={}", userId, e);
            throw new BusinessException(ReaderErrorCode.BOOK_UPLOAD_FAILED);
        } catch (SeaweedFsException e) {
            cleanupStored(storedKeys);
            log.error("Book storage upload failed: userId={}", userId, e);
            throw new BusinessException(ReaderErrorCode.BOOK_UPLOAD_FAILED);
        } catch (RuntimeException e) {
            cleanupStored(storedKeys);
            throw e;
        }
    }

    @Override
    public IPage<LibraryBookVO> page(Long userId, LibraryBookQueryDTO query) {
        Page<LibraryBook> page = new Page<>(query.effectivePage(), query.effectiveSize());
        LambdaQueryWrapper<LibraryBook> wrapper = new LambdaQueryWrapper<LibraryBook>()
                .eq(LibraryBook::getOwnerId, userId)
                .eq(LibraryBook::getDeleted, ReaderConstants.NOT_DELETED);
        if (query.keyword() != null && !query.keyword().isBlank()) {
            String kw = query.keyword().trim();
            wrapper.and(q -> q.like(LibraryBook::getTitle, kw).or().like(LibraryBook::getAuthor, kw));
        }
        wrapper.orderByDesc(LibraryBook::getCreateTime);

        Page<LibraryBook> result = bookMapper.selectPage(page, wrapper);
        Page<LibraryBookVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        List<LibraryBook> records = result.getRecords();
        if (records.isEmpty()) {
            voPage.setRecords(List.of());
            return voPage;
        }

        List<Long> bookIds = records.stream().map(LibraryBook::getId).toList();
        Set<Long> withCover = assetMapper.selectList(new LambdaQueryWrapper<BookAsset>()
                        .in(BookAsset::getBookId, bookIds)
                        .eq(BookAsset::getAssetType, ReaderConstants.ASSET_COVER)
                        .eq(BookAsset::getDeleted, ReaderConstants.NOT_DELETED))
                .stream().map(BookAsset::getBookId).collect(Collectors.toSet());
        Map<Long, ReadingProgress> progressByBook = progressMapper.selectList(
                        new LambdaQueryWrapper<ReadingProgress>()
                                .eq(ReadingProgress::getUserId, userId)
                                .in(ReadingProgress::getBookId, bookIds)
                                .eq(ReadingProgress::getDeleted, ReaderConstants.NOT_DELETED))
                .stream().collect(Collectors.toMap(ReadingProgress::getBookId, Function.identity(), (a, b) -> a));

        voPage.setRecords(records.stream()
                .map(book -> toVO(book, withCover.contains(book.getId()), progressByBook.get(book.getId())))
                .toList());
        return voPage;
    }

    @Override
    public LibraryBookVO get(Long bookId, Long userId) {
        LibraryBook book = requireOwnedBook(bookId, userId);
        boolean hasCover = findAsset(bookId, ReaderConstants.ASSET_COVER) != null;
        ReadingProgress progress = findProgress(bookId, userId);
        return toVO(book, hasCover, progress);
    }

    @Override
    @Transactional
    public LibraryBookVO update(Long bookId, LibraryBookUpdateDTO dto, Long userId) {
        requireOwnedBook(bookId, userId);
        String author = dto.author() == null || dto.author().isBlank() ? null : dto.author().trim();
        bookMapper.update(null, new LambdaUpdateWrapper<LibraryBook>()
                .set(LibraryBook::getTitle, dto.title().trim())
                .set(LibraryBook::getAuthor, author)
                .set(LibraryBook::getUpdateTime, LocalDateTime.now())
                .eq(LibraryBook::getId, bookId)
                .eq(LibraryBook::getOwnerId, userId)
                .eq(LibraryBook::getDeleted, ReaderConstants.NOT_DELETED));
        return get(bookId, userId);
    }

    @Override
    @Transactional
    public void delete(Long bookId, Long userId) {
        LibraryBook book = requireOwnedBook(bookId, userId);
        List<BookAsset> assets = assetMapper.selectList(new LambdaQueryWrapper<BookAsset>()
                .eq(BookAsset::getBookId, bookId)
                .eq(BookAsset::getDeleted, ReaderConstants.NOT_DELETED));
        // 先同步、幂等地删除对象存储中的全部资产；任一失败则中止，DB 保持不变，重试安全
        for (BookAsset asset : assets) {
            try {
                fileStorageService.delete(asset.getStorageKey());
            } catch (RuntimeException e) {
                log.error("Delete book asset from storage failed: bookId={}, storageKey={}",
                        bookId, asset.getStorageKey(), e);
                throw new BusinessException(ReaderErrorCode.BOOK_DELETE_STORAGE_FAILED);
            }
        }

        LocalDateTime now = LocalDateTime.now();
        bookMapper.update(null, new LambdaUpdateWrapper<LibraryBook>()
                .set(LibraryBook::getDeleted, ReaderConstants.DELETED)
                .set(LibraryBook::getUpdateTime, now)
                .eq(LibraryBook::getId, bookId)
                .eq(LibraryBook::getOwnerId, userId)
                .eq(LibraryBook::getDeleted, ReaderConstants.NOT_DELETED));
        assetMapper.update(null, new LambdaUpdateWrapper<BookAsset>()
                .set(BookAsset::getDeleted, ReaderConstants.DELETED)
                .set(BookAsset::getUpdateTime, now)
                .eq(BookAsset::getBookId, bookId)
                .eq(BookAsset::getDeleted, ReaderConstants.NOT_DELETED));
        progressMapper.update(null, new LambdaUpdateWrapper<ReadingProgress>()
                .set(ReadingProgress::getDeleted, ReaderConstants.DELETED)
                .set(ReadingProgress::getUpdateTime, now)
                .eq(ReadingProgress::getBookId, bookId)
                .eq(ReadingProgress::getUserId, userId)
                .eq(ReadingProgress::getDeleted, ReaderConstants.NOT_DELETED));
        bookmarkMapper.update(null, new LambdaUpdateWrapper<ReadingBookmark>()
                .set(ReadingBookmark::getDeleted, ReaderConstants.DELETED)
                .set(ReadingBookmark::getUpdateTime, now)
                .eq(ReadingBookmark::getBookId, bookId)
                .eq(ReadingBookmark::getUserId, userId)
                .eq(ReadingBookmark::getDeleted, ReaderConstants.NOT_DELETED));

        // 在线书：级联软删映射/章节/在线书本体并清理本人章节缓存，不影响其他用户
        if (book.getOnlineBookId() != null) {
            List<SourceBookMapping> mappings = mappingMapper.selectList(new LambdaQueryWrapper<SourceBookMapping>()
                    .eq(SourceBookMapping::getOwnerId, userId)
                    .eq(SourceBookMapping::getOnlineBookId, book.getOnlineBookId())
                    .eq(SourceBookMapping::getDeleted, ReaderConstants.NOT_DELETED));
            for (SourceBookMapping mapping : mappings) {
                sourceCacheService.clearMappingCache(userId, mapping.getId());
                onlineChapterMapper.update(null, new LambdaUpdateWrapper<OnlineChapter>()
                        .set(OnlineChapter::getDeleted, ReaderConstants.DELETED)
                        .set(OnlineChapter::getUpdateTime, now)
                        .eq(OnlineChapter::getOwnerId, userId)
                        .eq(OnlineChapter::getMappingId, mapping.getId())
                        .eq(OnlineChapter::getDeleted, ReaderConstants.NOT_DELETED));
            }
            if (!mappings.isEmpty()) {
                mappingMapper.update(null, new LambdaUpdateWrapper<SourceBookMapping>()
                        .set(SourceBookMapping::getDeleted, ReaderConstants.DELETED)
                        .set(SourceBookMapping::getUpdateTime, now)
                        .eq(SourceBookMapping::getOwnerId, userId)
                        .eq(SourceBookMapping::getOnlineBookId, book.getOnlineBookId())
                        .eq(SourceBookMapping::getDeleted, ReaderConstants.NOT_DELETED));
            }
            onlineBookMapper.update(null, new LambdaUpdateWrapper<OnlineBook>()
                    .set(OnlineBook::getDeleted, ReaderConstants.DELETED)
                    .set(OnlineBook::getUpdateTime, now)
                    .eq(OnlineBook::getId, book.getOnlineBookId())
                    .eq(OnlineBook::getOwnerId, userId)
                    .eq(OnlineBook::getDeleted, ReaderConstants.NOT_DELETED));
        }
    }

    @Override
    public void streamContent(Long bookId, Long userId, String rangeHeader, String ifRangeHeader,
                              String ifNoneMatchHeader, HttpServletResponse response) {
        LibraryBook book = requireOwnedBook(bookId, userId);
        BookAsset asset = findAsset(bookId, ReaderConstants.ASSET_ORIGINAL);
        if (asset == null) {
            throw new BusinessException(ReaderErrorCode.ASSET_NOT_FOUND);
        }

        response.setContentType(asset.getMimeType() != null
                ? asset.getMimeType() : "application/octet-stream");
        String fileName = asset.getFileName() != null ? asset.getFileName() : book.getTitle();
        response.setHeader("Content-Disposition", buildDisposition(fileName));
        response.setHeader("Accept-Ranges", "bytes");
        String etag = "\"" + (asset.getChecksum() != null ? asset.getChecksum() : asset.getId()) + "\"";
        response.setHeader("ETag", etag);
        response.setHeader("Cache-Control", "private, max-age=0, must-revalidate");

        if (etag.equals(ifNoneMatchHeader)) {
            response.setStatus(HttpServletResponse.SC_NOT_MODIFIED);
            return;
        }

        String effectiveRange = rangeHeader;
        if (ifRangeHeader != null && !ifRangeHeader.isBlank() && !ifRangeHeader.equals(etag)) {
            effectiveRange = null;
        }
        if (effectiveRange != null && effectiveRange.startsWith("bytes=")) {
            streamRange(response, asset, effectiveRange);
            return;
        }

        response.setStatus(HttpServletResponse.SC_OK);
        if (asset.getFileSize() != null) {
            response.setContentLengthLong(asset.getFileSize());
        }
        try (InputStream in = fileStorageService.retrieve(asset.getStorageKey());
             OutputStream out = response.getOutputStream()) {
            in.transferTo(out);
            out.flush();
        } catch (SeaweedFsException e) {
            log.error("SeaweedFS retrieve failed: storageKey={}", asset.getStorageKey(), e);
            throw new BusinessException(ReaderErrorCode.ASSET_STORAGE_ERROR);
        } catch (IOException e) {
            log.warn("Stream content failed: bookId={}", bookId, e);
        }
    }

    @Override
    public void streamCover(Long bookId, Long userId, HttpServletResponse response) {
        requireOwnedBook(bookId, userId);
        BookAsset asset = findAsset(bookId, ReaderConstants.ASSET_COVER);
        if (asset == null) {
            throw new BusinessException(ReaderErrorCode.ASSET_NOT_FOUND);
        }
        response.setContentType(asset.getMimeType() != null ? asset.getMimeType() : "image/jpeg");
        if (asset.getFileSize() != null) {
            response.setContentLengthLong(asset.getFileSize());
        }
        response.setHeader("Cache-Control", "private, max-age=3600, must-revalidate");
        response.setStatus(HttpServletResponse.SC_OK);
        try (InputStream in = fileStorageService.retrieve(asset.getStorageKey());
             OutputStream out = response.getOutputStream()) {
            in.transferTo(out);
            out.flush();
        } catch (SeaweedFsException e) {
            log.error("SeaweedFS retrieve cover failed: bookId={}", bookId, e);
            throw new BusinessException(ReaderErrorCode.ASSET_STORAGE_ERROR);
        } catch (IOException e) {
            log.warn("Stream cover failed: bookId={}", bookId, e);
        }
    }

    @Override
    public LibraryBook requireOwnedBook(Long bookId, Long userId) {
        LibraryBook book = bookMapper.selectOne(new LambdaQueryWrapper<LibraryBook>()
                .eq(LibraryBook::getId, bookId)
                .eq(LibraryBook::getOwnerId, userId)
                .eq(LibraryBook::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
        if (book == null) {
            throw new BusinessException(ReaderErrorCode.BOOK_NOT_FOUND);
        }
        return book;
    }

    private void streamRange(HttpServletResponse response, BookAsset asset, String rangeHeader) {
        long total = asset.getFileSize() != null ? asset.getFileSize() : -1L;
        if (total < 0) {
            response.setStatus(HttpServletResponse.SC_REQUESTED_RANGE_NOT_SATISFIABLE);
            return;
        }
        String spec = rangeHeader.substring("bytes=".length()).trim();
        if (spec.contains(",")) {
            rangeNotSatisfiable(response, total);
            return;
        }
        int dash = spec.indexOf('-');
        if (dash < 0) {
            rangeNotSatisfiable(response, total);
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
            rangeNotSatisfiable(response, total);
            return;
        }
        if (start < 0 || end >= total || start > end) {
            rangeNotSatisfiable(response, total);
            return;
        }

        response.setStatus(HttpServletResponse.SC_PARTIAL_CONTENT);
        response.setContentLengthLong(end - start + 1);
        response.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + total);
        try (InputStream in = fileStorageService.retrieveRange(asset.getStorageKey(), start, end);
             OutputStream out = response.getOutputStream()) {
            in.transferTo(out);
            out.flush();
        } catch (SeaweedFsException e) {
            log.error("SeaweedFS retrieveRange failed: storageKey={}", asset.getStorageKey(), e);
            throw new BusinessException(ReaderErrorCode.ASSET_STORAGE_ERROR);
        } catch (IOException e) {
            log.warn("Stream range failed: assetId={}, range={}", asset.getId(), rangeHeader, e);
        }
    }

    private void rangeNotSatisfiable(HttpServletResponse response, long total) {
        response.setHeader("Content-Range", "bytes */" + total);
        response.setStatus(HttpServletResponse.SC_REQUESTED_RANGE_NOT_SATISFIABLE);
    }

    private BookAsset findAsset(Long bookId, String assetType) {
        return assetMapper.selectOne(new LambdaQueryWrapper<BookAsset>()
                .eq(BookAsset::getBookId, bookId)
                .eq(BookAsset::getAssetType, assetType)
                .eq(BookAsset::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
    }

    private ReadingProgress findProgress(Long bookId, Long userId) {
        return progressMapper.selectOne(new LambdaQueryWrapper<ReadingProgress>()
                .eq(ReadingProgress::getUserId, userId)
                .eq(ReadingProgress::getBookId, bookId)
                .eq(ReadingProgress::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
    }

    private BookAsset buildAsset(Long bookId, String assetType, String fileName, String storageKey,
                                 String mimeType, long fileSize, String checksum) {
        BookAsset asset = new BookAsset();
        asset.setBookId(bookId);
        asset.setAssetType(assetType);
        asset.setFileName(fileName);
        asset.setStorageKey(storageKey);
        asset.setMimeType(mimeType);
        asset.setFileSize(fileSize);
        asset.setChecksum(checksum);
        asset.setDeleted(ReaderConstants.NOT_DELETED);
        return asset;
    }

    private LibraryBookVO toVO(LibraryBook book, boolean hasCover, ReadingProgress progress) {
        return new LibraryBookVO(
                String.valueOf(book.getId()),
                book.getFormat(),
                book.getTitle(),
                book.getAuthor(),
                book.getFileSize(),
                hasCover,
                progress == null ? null : progress.getPercentage(),
                progress == null ? null : progress.getUpdateTime(),
                book.getCreateTime(),
                book.getUpdateTime());
    }

    private String buildStorageKey(Long userId, String ext, boolean cover) {
        String date = LocalDate.now().format(DATE_DIR);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        return ReaderConstants.STORAGE_KEY_PREFIX + "/" + userId + "/" + date + "/"
                + uuid + (cover ? "-cover" : "") + "." + ext;
    }

    private String md5Hex(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return DigestUtils.md5Hex(in);
        } catch (IOException e) {
            throw new BusinessException(ReaderErrorCode.BOOK_UPLOAD_FAILED);
        }
    }

    private String sanitizeFileName(String name, String ext) {
        String safe = name == null ? "" : name;
        int slash = Math.max(safe.lastIndexOf('/'), safe.lastIndexOf('\\'));
        if (slash >= 0) {
            safe = safe.substring(slash + 1);
        }
        safe = safe.replaceAll("[\\r\\n\\t\"]", "_").trim();
        if (safe.isEmpty()) {
            safe = "book." + ext;
        }
        return safe.length() > 255 ? safe.substring(0, 255) : safe;
    }

    private String extensionForMime(String mime) {
        return switch (mime) {
            case "image/png" -> "png";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
    }

    private String buildDisposition(String fileName) {
        String safeName = fileName == null ? "book" : fileName.replaceAll("[\\r\\n\\t\"]", "_");
        String encoded = URLEncoder.encode(fileName != null ? fileName : "book", StandardCharsets.UTF_8)
                .replace("+", "%20");
        return "inline; filename=\"" + safeName + "\"; filename*=UTF-8''" + encoded;
    }

    private void cleanupStored(List<String> storedKeys) {
        for (String key : storedKeys) {
            try {
                fileStorageService.delete(key);
            } catch (Exception e) {
                log.warn("Cleanup stored book asset failed: key={}", key, e);
            }
        }
    }
}
