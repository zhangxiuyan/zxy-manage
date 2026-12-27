package xyz.zhangxiuyan.manage.reader.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.constants.ReaderConstants;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.entity.LibraryBook;
import xyz.zhangxiuyan.manage.reader.entity.OnlineBook;
import xyz.zhangxiuyan.manage.reader.entity.OnlineChapter;
import xyz.zhangxiuyan.manage.reader.entity.SourceBookMapping;
import xyz.zhangxiuyan.manage.reader.entity.dto.ChangeSourceApplyDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.ChangeSourceMatchDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.OnlineBookCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ChangeSourceMatchVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ChapterCandidateVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ChapterContentVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.OnlineBookVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.OnlineChapterVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.OnlineTocVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SearchResponseVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.mapper.BookSourceMapper;
import xyz.zhangxiuyan.manage.reader.mapper.LibraryBookMapper;
import xyz.zhangxiuyan.manage.reader.mapper.OnlineBookMapper;
import xyz.zhangxiuyan.manage.reader.mapper.OnlineChapterMapper;
import xyz.zhangxiuyan.manage.reader.mapper.SourceBookMappingMapper;
import xyz.zhangxiuyan.manage.reader.service.BookSourceService;
import xyz.zhangxiuyan.manage.reader.service.LibraryBookService;
import xyz.zhangxiuyan.manage.reader.service.OnlineBookService;
import xyz.zhangxiuyan.manage.reader.service.OnlineSearchService;
import xyz.zhangxiuyan.manage.reader.service.SourceCacheService;
import xyz.zhangxiuyan.manage.reader.source.SourceData;
import xyz.zhangxiuyan.manage.reader.source.SourceEngine;
import xyz.zhangxiuyan.manage.reader.source.SourceExtractor;
import xyz.zhangxiuyan.manage.reader.util.ChapterMatcher;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class OnlineBookServiceImpl implements OnlineBookService {

    private final LibraryBookService libraryBookService;
    private final LibraryBookMapper libraryBookMapper;
    private final OnlineBookMapper onlineBookMapper;
    private final SourceBookMappingMapper mappingMapper;
    private final OnlineChapterMapper chapterMapper;
    private final BookSourceMapper sourceMapper;
    private final BookSourceService bookSourceService;
    private final SourceEngine sourceEngine;
    private final SourceCacheService cacheService;
    private final OnlineSearchService searchService;
    private final ReaderOnlineProperties properties;

    @Override
    @Transactional
    public OnlineBookVO addToShelf(Long ownerId, OnlineBookCreateDTO dto) {
        BookSource source = bookSourceService.requireOwnedSource(ownerId, dto.sourceId());
        if (source.getEnabled() == null || source.getEnabled() != 1) {
            throw new BusinessException(ReaderErrorCode.SOURCE_DISABLED);
        }
        String bookUrl = SourceExtractor.resolveHttpUrl(source.getBookSourceUrl(), dto.bookUrl());
        if (bookUrl == null) {
            throw new BusinessException(ReaderErrorCode.ONLINE_BOOK_INVALID);
        }
        OnlineBook online = new OnlineBook();
        online.setOwnerId(ownerId);
        online.setTitle(truncate(dto.bookName().trim(), 255));
        online.setAuthor(truncateNullable(dto.author(), 200));
        online.setKind(truncateNullable(dto.kind(), 255));
        online.setWordCount(truncateNullable(dto.wordCount(), 64));
        online.setLastChapter(truncateNullable(dto.lastChapter(), 255));
        online.setIntro(dto.intro() == null ? null : truncate(dto.intro(), 20000));
        online.setCoverUrl(truncateNullable(SourceExtractor.resolveHttpUrl(bookUrl, dto.coverUrl()), 1024));
        online.setDeleted(ReaderConstants.NOT_DELETED);
        onlineBookMapper.insert(online);

        LibraryBook library = new LibraryBook();
        library.setOwnerId(ownerId);
        library.setFormat(ReaderConstants.FORMAT_ONLINE);
        library.setTitle(online.getTitle());
        library.setAuthor(online.getAuthor());
        library.setFileSize(0L);
        library.setOnlineBookId(online.getId());
        library.setDeleted(ReaderConstants.NOT_DELETED);
        libraryBookMapper.insert(library);

        SourceBookMapping mapping = new SourceBookMapping();
        mapping.setOwnerId(ownerId);
        mapping.setOnlineBookId(online.getId());
        mapping.setSourceId(source.getId());
        mapping.setSourceBookUrl(bookUrl);
        mapping.setBookName(online.getTitle());
        mapping.setAuthor(online.getAuthor());
        mapping.setCoverUrl(online.getCoverUrl());
        mapping.setSelected(1);
        mapping.setDeleted(ReaderConstants.NOT_DELETED);
        mappingMapper.insert(mapping);

        return toOnlineBookVO(library, online, mapping, source.getName());
    }

    @Override
    public OnlineBookVO detail(Long ownerId, Long bookId) {
        LibraryBook library = requireOnlineLibraryBook(ownerId, bookId);
        OnlineBook online = requireOnlineBook(ownerId, library.getOnlineBookId());
        SourceBookMapping mapping = requireSelectedMapping(ownerId, online.getId());
        BookSource source = findSource(ownerId, mapping.getSourceId());
        return toOnlineBookVO(library, online, mapping, source == null ? null : source.getName());
    }

    @Override
    public OnlineTocVO getToc(Long ownerId, Long bookId) {
        LibraryBook library = requireOnlineLibraryBook(ownerId, bookId);
        OnlineBook online = requireOnlineBook(ownerId, library.getOnlineBookId());
        SourceBookMapping mapping = requireSelectedMapping(ownerId, online.getId());
        BookSource source = findSource(ownerId, mapping.getSourceId());
        return toTocVO(ownerId, online, mapping, source);
    }

    @Override
    @Transactional
    public OnlineTocVO refreshToc(Long ownerId, Long bookId) {
        LibraryBook library = requireOnlineLibraryBook(ownerId, bookId);
        OnlineBook online = requireOnlineBook(ownerId, library.getOnlineBookId());
        SourceBookMapping mapping = requireSelectedMapping(ownerId, online.getId());
        BookSource source = bookSourceService.requireOwnedSource(ownerId, mapping.getSourceId());
        requireEnabled(source);

        SourceData.BookDetail detail = sourceEngine.fetchDetail(ownerId, source, mapping.getSourceBookUrl(), true, false);
        List<SourceData.TocItem> tocItems = sourceEngine.fetchToc(ownerId, source, mapping.getSourceBookUrl(), true, false);
        applyDetailToOnlineAndMapping(online, mapping, detail);
        onlineBookMapper.updateById(online);
        mappingMapper.updateById(mapping);
        if (detail.name() != null && !detail.name().isBlank()) {
            library.setTitle(online.getTitle());
        }
        if (detail.author() != null && !detail.author().isBlank()) {
            library.setAuthor(online.getAuthor());
        }
        libraryBookMapper.updateById(library);
        upsertChapters(ownerId, mapping.getId(), tocItems);
        return toTocVO(ownerId, online, mapping, source);
    }

    @Override
    public ChapterContentVO chapterContent(Long ownerId, Long bookId, Long chapterId, boolean refresh) {
        LibraryBook library = requireOnlineLibraryBook(ownerId, bookId);
        OnlineBook online = requireOnlineBook(ownerId, library.getOnlineBookId());
        SourceBookMapping mapping = requireSelectedMapping(ownerId, online.getId());
        OnlineChapter chapter = chapterMapper.selectOne(new LambdaQueryWrapper<OnlineChapter>()
                .eq(OnlineChapter::getId, chapterId)
                .eq(OnlineChapter::getOwnerId, ownerId)
                .eq(OnlineChapter::getMappingId, mapping.getId())
                .eq(OnlineChapter::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
        if (chapter == null) {
            throw new BusinessException(ReaderErrorCode.CHAPTER_NOT_FOUND);
        }
        BookSource source = bookSourceService.requireOwnedSource(ownerId, mapping.getSourceId());

        String html = null;
        boolean fromCache = false;
        if (!refresh) {
            SourceCacheService.ChapterCacheEntry cached = cacheService.getChapter(
                    ownerId, mapping.getId(), source.getSourceVersion(), chapter.getChapterUrl());
            if (cached != null) {
                html = cached.html();
                fromCache = true;
            }
        }
        if (html == null) {
            requireEnabled(source);
            try {
                html = sourceEngine.fetchContent(ownerId, source, chapter.getChapterUrl(), false);
            } catch (BusinessException e) {
                throw e;
            }
            if (html == null) {
                html = "";
            }
            cacheService.putChapter(ownerId, mapping.getId(), source.getSourceVersion(),
                    chapter.getChapterUrl(),
                    new SourceCacheService.ChapterCacheEntry(chapter.getTitle(), html));
        }

        int order = chapter.getOrderIndex() == null ? 0 : chapter.getOrderIndex();
        OnlineChapter prev = chapterMapper.selectOne(new LambdaQueryWrapper<OnlineChapter>()
                .eq(OnlineChapter::getOwnerId, ownerId)
                .eq(OnlineChapter::getMappingId, mapping.getId())
                .eq(OnlineChapter::getDeleted, ReaderConstants.NOT_DELETED)
                .lt(OnlineChapter::getOrderIndex, order)
                .orderByDesc(OnlineChapter::getOrderIndex)
                .last("LIMIT 1"));
        OnlineChapter next = chapterMapper.selectOne(new LambdaQueryWrapper<OnlineChapter>()
                .eq(OnlineChapter::getOwnerId, ownerId)
                .eq(OnlineChapter::getMappingId, mapping.getId())
                .eq(OnlineChapter::getDeleted, ReaderConstants.NOT_DELETED)
                .gt(OnlineChapter::getOrderIndex, order)
                .orderByAsc(OnlineChapter::getOrderIndex)
                .last("LIMIT 1"));
        return new ChapterContentVO(
                String.valueOf(chapter.getId()),
                chapter.getTitle(),
                chapter.getChapterUrl(),
                order,
                prev == null ? null : String.valueOf(prev.getId()),
                next == null ? null : String.valueOf(next.getId()),
                html,
                fromCache);
    }

    @Override
    public SearchResponseVO changeSourceSearch(Long ownerId, Long bookId, String keyword) {
        LibraryBook library = requireOnlineLibraryBook(ownerId, bookId);
        OnlineBook online = requireOnlineBook(ownerId, library.getOnlineBookId());
        String kw = keyword != null && !keyword.isBlank() ? keyword.trim() : online.getTitle();
        return searchService.search(ownerId, kw);
    }

    @Override
    @Transactional
    public ChangeSourceMatchVO matchChangeSource(Long ownerId, Long bookId, ChangeSourceMatchDTO dto) {
        LibraryBook library = requireOnlineLibraryBook(ownerId, bookId);
        OnlineBook online = requireOnlineBook(ownerId, library.getOnlineBookId());
        SourceBookMapping currentMapping = requireSelectedMapping(ownerId, online.getId());

        BookSource newSource = bookSourceService.requireOwnedSource(ownerId, dto.sourceId());
        requireEnabled(newSource);
        String bookUrl = SourceExtractor.resolveHttpUrl(newSource.getBookSourceUrl(), dto.bookUrl());
        if (bookUrl == null) {
            throw new BusinessException(ReaderErrorCode.ONLINE_BOOK_INVALID);
        }

        OnlineChapter currentChapter = null;
        if (dto.currentChapterId() != null) {
            currentChapter = chapterMapper.selectOne(new LambdaQueryWrapper<OnlineChapter>()
                    .eq(OnlineChapter::getId, dto.currentChapterId())
                    .eq(OnlineChapter::getOwnerId, ownerId)
                    .eq(OnlineChapter::getMappingId, currentMapping.getId())
                    .eq(OnlineChapter::getDeleted, ReaderConstants.NOT_DELETED)
                    .last("LIMIT 1"));
            if (currentChapter == null) {
                throw new BusinessException(ReaderErrorCode.CHAPTER_NOT_FOUND);
            }
        }

        // 查找或创建目标映射（selected=0，等匹配后由 applied/apply 决定）
        SourceBookMapping newMapping = mappingMapper.selectOne(new LambdaQueryWrapper<SourceBookMapping>()
                .eq(SourceBookMapping::getOwnerId, ownerId)
                .eq(SourceBookMapping::getOnlineBookId, online.getId())
                .eq(SourceBookMapping::getSourceId, newSource.getId())
                .eq(SourceBookMapping::getSourceBookUrl, bookUrl)
                .eq(SourceBookMapping::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
        boolean isNewMapping = newMapping == null;
        if (isNewMapping) {
            newMapping = new SourceBookMapping();
            newMapping.setOwnerId(ownerId);
            newMapping.setOnlineBookId(online.getId());
            newMapping.setSourceId(newSource.getId());
            newMapping.setSourceBookUrl(bookUrl);
            newMapping.setBookName(truncate(firstNonNull(dto.bookName(), online.getTitle()), 255));
            newMapping.setAuthor(truncateNullable(firstNonNull(dto.author(), online.getAuthor()), 200));
            newMapping.setCoverUrl(online.getCoverUrl());
            newMapping.setSelected(0);
            newMapping.setDeleted(ReaderConstants.NOT_DELETED);
            mappingMapper.insert(newMapping);
        } else {
            if (dto.bookName() != null && !dto.bookName().isBlank()) {
                newMapping.setBookName(truncate(dto.bookName(), 255));
            }
            if (dto.author() != null && !dto.author().isBlank()) {
                newMapping.setAuthor(truncate(dto.author(), 200));
            }
        }

        SourceData.BookDetail detail = sourceEngine.fetchDetail(ownerId, newSource, bookUrl, true, false);
        List<SourceData.TocItem> tocItems = sourceEngine.fetchToc(ownerId, newSource, bookUrl, true, false);
        if (detail.name() != null && !detail.name().isBlank()) {
            newMapping.setBookName(truncate(detail.name(), 255));
        }
        if (detail.author() != null && !detail.author().isBlank()) {
            newMapping.setAuthor(truncate(detail.author(), 200));
        }
        if (detail.coverUrl() != null && !detail.coverUrl().isBlank()) {
            newMapping.setCoverUrl(truncate(detail.coverUrl(), 1024));
        }
        newMapping.setUpdateTime(LocalDateTime.now());
        mappingMapper.updateById(newMapping);
        upsertChapters(ownerId, newMapping.getId(), tocItems);

        List<OnlineChapter> newChapters = chapterMapper.selectList(new LambdaQueryWrapper<OnlineChapter>()
                .eq(OnlineChapter::getOwnerId, ownerId)
                .eq(OnlineChapter::getMappingId, newMapping.getId())
                .eq(OnlineChapter::getDeleted, ReaderConstants.NOT_DELETED)
                .orderByAsc(OnlineChapter::getOrderIndex));
        List<ChapterCandidateVO> candidates = computeCandidates(ownerId, currentMapping, currentChapter,
                newMapping, newSource, newChapters);

        boolean high = !candidates.isEmpty()
                && candidates.get(0).score() >= properties.getChangeSourceHighConfidence();
        String matchedChapterId = candidates.isEmpty() ? null : candidates.get(0).chapterId();
        if (high) {
            applySelectedMapping(ownerId, online.getId(), newMapping.getId());
        }
        return new ChangeSourceMatchVO(
                String.valueOf(newMapping.getId()),
                String.valueOf(newSource.getId()),
                newSource.getName(),
                high ? "high" : "low",
                high,
                matchedChapterId,
                candidates);
    }

    @Override
    @Transactional
    public ChangeSourceMatchVO applyChangeSource(Long ownerId, Long bookId, ChangeSourceApplyDTO dto) {
        LibraryBook library = requireOnlineLibraryBook(ownerId, bookId);
        OnlineBook online = requireOnlineBook(ownerId, library.getOnlineBookId());
        SourceBookMapping mapping = mappingMapper.selectOne(new LambdaQueryWrapper<SourceBookMapping>()
                .eq(SourceBookMapping::getId, dto.mappingId())
                .eq(SourceBookMapping::getOwnerId, ownerId)
                .eq(SourceBookMapping::getOnlineBookId, online.getId())
                .eq(SourceBookMapping::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
        if (mapping == null) {
            throw new BusinessException(ReaderErrorCode.ONLINE_MAPPING_NOT_FOUND);
        }
        OnlineChapter chapter;
        if (dto.chapterId() != null) {
            chapter = chapterMapper.selectOne(new LambdaQueryWrapper<OnlineChapter>()
                    .eq(OnlineChapter::getId, dto.chapterId())
                    .eq(OnlineChapter::getOwnerId, ownerId)
                    .eq(OnlineChapter::getMappingId, mapping.getId())
                    .eq(OnlineChapter::getDeleted, ReaderConstants.NOT_DELETED)
                    .last("LIMIT 1"));
            if (chapter == null) {
                throw new BusinessException(ReaderErrorCode.CHAPTER_NOT_FOUND);
            }
        } else {
            chapter = chapterMapper.selectOne(new LambdaQueryWrapper<OnlineChapter>()
                    .eq(OnlineChapter::getOwnerId, ownerId)
                    .eq(OnlineChapter::getMappingId, mapping.getId())
                    .eq(OnlineChapter::getDeleted, ReaderConstants.NOT_DELETED)
                    .orderByAsc(OnlineChapter::getOrderIndex)
                    .last("LIMIT 1"));
        }
        applySelectedMapping(ownerId, online.getId(), mapping.getId());
        BookSource source = findSource(ownerId, mapping.getSourceId());
        return new ChangeSourceMatchVO(
                String.valueOf(mapping.getId()),
                String.valueOf(mapping.getSourceId()),
                source == null ? null : source.getName(),
                "manual",
                true,
                chapter == null ? null : String.valueOf(chapter.getId()),
                List.of());
    }

    // ---------------------------------------------------------------- matching

    private List<ChapterCandidateVO> computeCandidates(Long ownerId, SourceBookMapping currentMapping,
                                                       OnlineChapter currentChapter, SourceBookMapping newMapping,
                                                       BookSource newSource, List<OnlineChapter> newChapters) {
        int currentIndex = currentChapter == null || currentChapter.getOrderIndex() == null
                ? -1 : currentChapter.getOrderIndex();
        String currentTitle = currentChapter == null ? null : currentChapter.getTitle();
        String currentFingerprint = resolveCurrentFingerprint(ownerId, currentMapping, currentChapter);
        int limit = Math.max(1, properties.getChangeSourceCandidateLimit());

        record Preliminary(OnlineChapter chapter, double titleScore, double orderScore, double baseScore) {
        }
        List<Preliminary> preliminaries = new ArrayList<>();
        for (OnlineChapter chapter : newChapters) {
            int index = chapter.getOrderIndex() == null ? 0 : chapter.getOrderIndex();
            double titleScore = ChapterMatcher.titleScore(currentTitle, chapter.getTitle());
            double orderScore = ChapterMatcher.orderScore(currentIndex, index);
            double base = ChapterMatcher.combinedScore(titleScore, orderScore, null);
            preliminaries.add(new Preliminary(chapter, titleScore, orderScore, base));
        }
        preliminaries.sort(Comparator.comparingDouble((Preliminary p) -> p.baseScore()).reversed());
        List<Preliminary> shortlist = preliminaries.subList(0, Math.min(limit, preliminaries.size()));

        List<ChapterCandidateVO> candidates = new ArrayList<>();
        for (Preliminary p : shortlist) {
            Double fingerprintScore = null;
            if (currentFingerprint != null) {
                String candidateContent = loadCandidateContent(ownerId, newMapping, newSource, p.chapter());
                if (candidateContent != null) {
                    String candidateFp = ChapterMatcher.normalizeContentPrefix(candidateContent, 100);
                    fingerprintScore = ChapterMatcher.fingerprintScore(currentFingerprint, candidateFp);
                }
            }
            double score = ChapterMatcher.combinedScore(p.titleScore(), p.orderScore(), fingerprintScore);
            int index = p.chapter().getOrderIndex() == null ? 0 : p.chapter().getOrderIndex();
            candidates.add(new ChapterCandidateVO(
                    String.valueOf(p.chapter().getId()),
                    p.chapter().getTitle(),
                    index,
                    p.chapter().getChapterUrl(),
                    round4(score),
                    round4(p.titleScore()),
                    round4(p.orderScore()),
                    round4(fingerprintScore == null ? 0.0 : fingerprintScore),
                    buildReason(p.titleScore(), p.orderScore(), fingerprintScore)));
        }
        candidates.sort(Comparator.comparingDouble(ChapterCandidateVO::score).reversed());
        return candidates;
    }

    private String resolveCurrentFingerprint(Long ownerId, SourceBookMapping currentMapping,
                                             OnlineChapter currentChapter) {
        if (currentChapter == null) {
            return null;
        }
        BookSource currentSource = findSource(ownerId, currentMapping.getSourceId());
        if (currentSource == null) {
            return null;
        }
        String content = null;
        SourceCacheService.ChapterCacheEntry cached = cacheService.getChapter(ownerId, currentMapping.getId(),
                currentSource.getSourceVersion(), currentChapter.getChapterUrl());
        if (cached != null) {
            content = cached.html();
        } else if (currentSource.getEnabled() != null && currentSource.getEnabled() == 1) {
            try {
                content = sourceEngine.fetchContent(ownerId, currentSource, currentChapter.getChapterUrl(), false);
            } catch (Exception ignored) {
                // 当前章节正文不可得时回退为仅标题/序号匹配
            }
        }
        if (content == null) {
            return null;
        }
        String fingerprint = ChapterMatcher.normalizeContentPrefix(content, 100);
        return fingerprint.isEmpty() ? null : fingerprint;
    }

    private String loadCandidateContent(Long ownerId, SourceBookMapping mapping, BookSource source,
                                        OnlineChapter chapter) {
        if (chapter == null || chapter.getChapterUrl() == null) {
            return null;
        }
        SourceCacheService.ChapterCacheEntry cached = cacheService.getChapter(ownerId, mapping.getId(),
                source.getSourceVersion(), chapter.getChapterUrl());
        if (cached != null) {
            return cached.html();
        }
        if (source.getEnabled() == null || source.getEnabled() != 1) {
            return null;
        }
        try {
            String html = sourceEngine.fetchContent(ownerId, source, chapter.getChapterUrl(), false);
            if (html != null) {
                cacheService.putChapter(ownerId, mapping.getId(), source.getSourceVersion(),
                        chapter.getChapterUrl(),
                        new SourceCacheService.ChapterCacheEntry(chapter.getTitle(), html));
            }
            return html;
        } catch (Exception e) {
            return null;
        }
    }

    private String buildReason(double titleScore, double orderScore, Double fingerprintScore) {
        List<String> parts = new ArrayList<>();
        if (titleScore >= 0.75) {
            parts.add("标题匹配");
        } else if (titleScore >= 0.4) {
            parts.add("标题相近");
        }
        if (orderScore >= 0.8) {
            parts.add("章节序号接近");
        }
        if (fingerprintScore != null && fingerprintScore >= 0.6) {
            parts.add("正文指纹相似");
        }
        return parts.isEmpty() ? "弱匹配" : String.join(" + ", parts);
    }

    private double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    // ---------------------------------------------------------------- helpers

    private LibraryBook requireOnlineLibraryBook(Long ownerId, Long bookId) {
        LibraryBook library = libraryBookService.requireOwnedBook(bookId, ownerId);
        if (!ReaderConstants.FORMAT_ONLINE.equals(library.getFormat()) || library.getOnlineBookId() == null) {
            throw new BusinessException(ReaderErrorCode.ONLINE_BOOK_NOT_FOUND);
        }
        return library;
    }

    private OnlineBook requireOnlineBook(Long ownerId, Long onlineBookId) {
        OnlineBook online = onlineBookMapper.selectOne(new LambdaQueryWrapper<OnlineBook>()
                .eq(OnlineBook::getId, onlineBookId)
                .eq(OnlineBook::getOwnerId, ownerId)
                .eq(OnlineBook::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
        if (online == null) {
            throw new BusinessException(ReaderErrorCode.ONLINE_BOOK_NOT_FOUND);
        }
        return online;
    }

    private SourceBookMapping requireSelectedMapping(Long ownerId, Long onlineBookId) {
        SourceBookMapping mapping = mappingMapper.selectOne(new LambdaQueryWrapper<SourceBookMapping>()
                .eq(SourceBookMapping::getOwnerId, ownerId)
                .eq(SourceBookMapping::getOnlineBookId, onlineBookId)
                .eq(SourceBookMapping::getSelected, 1)
                .eq(SourceBookMapping::getDeleted, ReaderConstants.NOT_DELETED)
                .orderByDesc(SourceBookMapping::getUpdateTime)
                .last("LIMIT 1"));
        if (mapping == null) {
            mapping = mappingMapper.selectOne(new LambdaQueryWrapper<SourceBookMapping>()
                    .eq(SourceBookMapping::getOwnerId, ownerId)
                    .eq(SourceBookMapping::getOnlineBookId, onlineBookId)
                    .eq(SourceBookMapping::getDeleted, ReaderConstants.NOT_DELETED)
                    .orderByDesc(SourceBookMapping::getCreateTime)
                    .last("LIMIT 1"));
            if (mapping != null) {
                mapping.setSelected(1);
                mapping.setUpdateTime(LocalDateTime.now());
                mappingMapper.updateById(mapping);
            }
        }
        if (mapping == null) {
            throw new BusinessException(ReaderErrorCode.ONLINE_MAPPING_NOT_FOUND);
        }
        return mapping;
    }

    private BookSource findSource(Long ownerId, Long sourceId) {
        if (sourceId == null) {
            return null;
        }
        return sourceMapper.selectOne(new LambdaQueryWrapper<BookSource>()
                .eq(BookSource::getId, sourceId)
                .eq(BookSource::getOwnerId, ownerId)
                .last("LIMIT 1"));
    }

    private void requireEnabled(BookSource source) {
        if (source.getEnabled() == null || source.getEnabled() != 1) {
            throw new BusinessException(ReaderErrorCode.SOURCE_DISABLED);
        }
    }

    private void applyDetailToOnlineAndMapping(OnlineBook online, SourceBookMapping mapping,
                                               SourceData.BookDetail detail) {
        if (detail.name() != null && !detail.name().isBlank()) {
            online.setTitle(truncate(detail.name(), 255));
            mapping.setBookName(online.getTitle());
        }
        if (detail.author() != null && !detail.author().isBlank()) {
            online.setAuthor(truncate(detail.author(), 200));
            mapping.setAuthor(online.getAuthor());
        }
        if (detail.kind() != null && !detail.kind().isBlank()) {
            online.setKind(truncate(detail.kind(), 255));
        }
        if (detail.wordCount() != null && !detail.wordCount().isBlank()) {
            online.setWordCount(truncate(detail.wordCount(), 64));
        }
        if (detail.intro() != null && !detail.intro().isBlank()) {
            online.setIntro(truncate(detail.intro(), 20000));
        }
        if (detail.lastChapter() != null && !detail.lastChapter().isBlank()) {
            online.setLastChapter(truncate(detail.lastChapter(), 255));
        }
        if (detail.coverUrl() != null && !detail.coverUrl().isBlank()) {
            online.setCoverUrl(truncate(detail.coverUrl(), 1024));
            mapping.setCoverUrl(online.getCoverUrl());
        }
        online.setUpdateTime(LocalDateTime.now());
        mapping.setUpdateTime(LocalDateTime.now());
    }

    private void upsertChapters(Long ownerId, Long mappingId, List<SourceData.TocItem> items) {
        List<OnlineChapter> existing = chapterMapper.selectList(new LambdaQueryWrapper<OnlineChapter>()
                .eq(OnlineChapter::getOwnerId, ownerId)
                .eq(OnlineChapter::getMappingId, mappingId)
                .orderByAsc(OnlineChapter::getCreateTime));
        Map<String, OnlineChapter> byUrl = new LinkedHashMap<>();
        for (OnlineChapter chapter : existing) {
            byUrl.putIfAbsent(chapter.getChapterUrl(), chapter);
        }
        Set<Long> seenIds = new HashSet<>();
        int index = 0;
        for (SourceData.TocItem item : items) {
            if (item == null || item.url() == null || item.url().isBlank()) {
                continue;
            }
            String title = truncate(item.title() == null || item.title().isBlank() ? "未命名章节" : item.title(), 512);
            OnlineChapter row = byUrl.get(item.url());
            if (row != null) {
                boolean changed = row.getDeleted() == null || row.getDeleted() != 0
                        || !Objects.equals(row.getTitle(), title)
                        || !Objects.equals(row.getOrderIndex(), index);
                if (changed) {
                    row.setTitle(title);
                    row.setOrderIndex(index);
                    row.setDeleted(ReaderConstants.NOT_DELETED);
                    row.setUpdateTime(LocalDateTime.now());
                    chapterMapper.updateById(row);
                }
                seenIds.add(row.getId());
            } else {
                OnlineChapter created = new OnlineChapter();
                created.setOwnerId(ownerId);
                created.setMappingId(mappingId);
                created.setChapterUrl(truncate(item.url(), 1024));
                created.setTitle(title);
                created.setOrderIndex(index);
                created.setDeleted(ReaderConstants.NOT_DELETED);
                chapterMapper.insert(created);
                seenIds.add(created.getId());
                byUrl.put(item.url(), created);
            }
            index++;
        }
        for (OnlineChapter chapter : existing) {
            if (chapter.getDeleted() != null && chapter.getDeleted() == 0 && !seenIds.contains(chapter.getId())) {
                chapter.setDeleted(ReaderConstants.DELETED);
                chapter.setUpdateTime(LocalDateTime.now());
                chapterMapper.updateById(chapter);
            }
        }
    }

    private void applySelectedMapping(Long ownerId, Long onlineBookId, Long selectedMappingId) {
        LocalDateTime now = LocalDateTime.now();
        mappingMapper.update(null, new LambdaUpdateWrapper<SourceBookMapping>()
                .set(SourceBookMapping::getSelected, 0)
                .set(SourceBookMapping::getUpdateTime, now)
                .eq(SourceBookMapping::getOwnerId, ownerId)
                .eq(SourceBookMapping::getOnlineBookId, onlineBookId)
                .eq(SourceBookMapping::getSelected, 1)
                .eq(SourceBookMapping::getDeleted, ReaderConstants.NOT_DELETED));
        mappingMapper.update(null, new LambdaUpdateWrapper<SourceBookMapping>()
                .set(SourceBookMapping::getSelected, 1)
                .set(SourceBookMapping::getUpdateTime, now)
                .eq(SourceBookMapping::getId, selectedMappingId)
                .eq(SourceBookMapping::getOwnerId, ownerId));
    }

    private OnlineBookVO toOnlineBookVO(LibraryBook library, OnlineBook online,
                                        SourceBookMapping mapping, String sourceName) {
        return new OnlineBookVO(
                String.valueOf(library.getId()),
                String.valueOf(online.getId()),
                firstNonNull(online.getTitle(), mapping.getBookName()),
                firstNonNull(online.getAuthor(), mapping.getAuthor()),
                online.getKind(),
                online.getWordCount(),
                online.getIntro(),
                online.getLastChapter(),
                firstNonNull(online.getCoverUrl(), mapping.getCoverUrl()),
                mapping.getSourceId() == null ? null : String.valueOf(mapping.getSourceId()),
                sourceName,
                String.valueOf(mapping.getId()),
                mapping.getSourceBookUrl());
    }

    private OnlineTocVO toTocVO(Long ownerId, OnlineBook online, SourceBookMapping mapping, BookSource source) {
        List<OnlineChapter> chapters = chapterMapper.selectList(new LambdaQueryWrapper<OnlineChapter>()
                .eq(OnlineChapter::getOwnerId, ownerId)
                .eq(OnlineChapter::getMappingId, mapping.getId())
                .eq(OnlineChapter::getDeleted, ReaderConstants.NOT_DELETED)
                .orderByAsc(OnlineChapter::getOrderIndex)
                .orderByAsc(OnlineChapter::getCreateTime));
        List<OnlineChapterVO> vos = chapters.stream()
                .map(chapter -> new OnlineChapterVO(
                        String.valueOf(chapter.getId()),
                        chapter.getTitle(),
                        chapter.getChapterUrl(),
                        chapter.getOrderIndex() == null ? 0 : chapter.getOrderIndex()))
                .toList();
        return new OnlineTocVO(
                String.valueOf(mapping.getId()),
                mapping.getSourceId() == null ? null : String.valueOf(mapping.getSourceId()),
                source == null ? null : source.getName(),
                mapping.getSourceBookUrl(),
                firstNonNull(mapping.getBookName(), online.getTitle()),
                firstNonNull(mapping.getAuthor(), online.getAuthor()),
                vos);
    }

    private String firstNonNull(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }

    private String truncateNullable(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return truncate(value.trim(), max);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }
}
