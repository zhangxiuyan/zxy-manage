package xyz.zhangxiuyan.manage.reader.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.constants.ReaderConstants;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.entity.LibraryBook;
import xyz.zhangxiuyan.manage.reader.entity.OnlineBook;
import xyz.zhangxiuyan.manage.reader.entity.OnlineChapter;
import xyz.zhangxiuyan.manage.reader.entity.SourceBookMapping;
import xyz.zhangxiuyan.manage.reader.entity.dto.OnlineBookCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ChapterContentVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.mapper.BookSourceMapper;
import xyz.zhangxiuyan.manage.reader.mapper.LibraryBookMapper;
import xyz.zhangxiuyan.manage.reader.mapper.OnlineBookMapper;
import xyz.zhangxiuyan.manage.reader.mapper.OnlineChapterMapper;
import xyz.zhangxiuyan.manage.reader.mapper.SourceBookMappingMapper;
import xyz.zhangxiuyan.manage.reader.service.BookSourceService;
import xyz.zhangxiuyan.manage.reader.service.LibraryBookService;
import xyz.zhangxiuyan.manage.reader.service.OnlineSearchService;
import xyz.zhangxiuyan.manage.reader.service.SourceCacheService;
import xyz.zhangxiuyan.manage.reader.source.SourceEngine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OnlineBookServiceImplTest {

    @Mock
    private LibraryBookService libraryBookService;
    @Mock
    private LibraryBookMapper libraryBookMapper;
    @Mock
    private OnlineBookMapper onlineBookMapper;
    @Mock
    private SourceBookMappingMapper mappingMapper;
    @Mock
    private OnlineChapterMapper chapterMapper;
    @Mock
    private BookSourceMapper sourceMapper;
    @Mock
    private BookSourceService bookSourceService;
    @Mock
    private SourceEngine sourceEngine;
    @Mock
    private SourceCacheService cacheService;
    @Mock
    private OnlineSearchService searchService;

    private OnlineBookServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OnlineBookServiceImpl(libraryBookService, libraryBookMapper, onlineBookMapper,
                mappingMapper, chapterMapper, sourceMapper, bookSourceService, sourceEngine,
                cacheService, searchService, new ReaderOnlineProperties());
    }

    private LibraryBook onlineLibraryBook() {
        LibraryBook book = new LibraryBook();
        book.setId(100L);
        book.setOwnerId(9L);
        book.setFormat(ReaderConstants.FORMAT_ONLINE);
        book.setOnlineBookId(20L);
        book.setTitle("在线书");
        return book;
    }

    private OnlineBook onlineBook() {
        OnlineBook online = new OnlineBook();
        online.setId(20L);
        online.setOwnerId(9L);
        online.setTitle("在线书");
        return online;
    }

    private SourceBookMapping mapping() {
        SourceBookMapping mapping = new SourceBookMapping();
        mapping.setId(30L);
        mapping.setOwnerId(9L);
        mapping.setOnlineBookId(20L);
        mapping.setSourceId(40L);
        mapping.setSelected(1);
        mapping.setDeleted(0);
        mapping.setSourceBookUrl("https://source.example.com/b/1");
        return mapping;
    }

    private BookSource source(int enabled) {
        BookSource source = new BookSource();
        source.setId(40L);
        source.setOwnerId(9L);
        source.setName("源");
        source.setEnabled(enabled);
        source.setDeleted(0);
        source.setBookSourceUrl("https://source.example.com");
        source.setSourceVersion("v1");
        return source;
    }

    private OnlineChapter chapter() {
        OnlineChapter chapter = new OnlineChapter();
        chapter.setId(50L);
        chapter.setOwnerId(9L);
        chapter.setMappingId(30L);
        chapter.setTitle("第一章");
        chapter.setChapterUrl("https://source.example.com/c/1");
        chapter.setOrderIndex(0);
        chapter.setDeleted(0);
        return chapter;
    }

    private void stubOwnedOnlineBook() {
        when(libraryBookService.requireOwnedBook(100L, 9L)).thenReturn(onlineLibraryBook());
        when(onlineBookMapper.selectOne(any())).thenReturn(onlineBook());
        when(mappingMapper.selectOne(any())).thenReturn(mapping());
    }

    @Test
    @DisplayName("章节命中缓存时即使书源已停用仍可读（缓存可读）")
    void chapterContentReadableFromCacheWhenSourceDisabled() {
        stubOwnedOnlineBook();
        when(bookSourceService.requireOwnedSource(9L, 40L)).thenReturn(source(0));
        when(chapterMapper.selectOne(any())).thenReturn(chapter(), null, null);
        when(cacheService.getChapter(9L, 30L, "v1", "https://source.example.com/c/1"))
                .thenReturn(new SourceCacheService.ChapterCacheEntry("第一章", "<p>缓存正文</p>"));

        ChapterContentVO vo = service.chapterContent(9L, 100L, 50L, false);

        assertThat(vo.fromCache()).isTrue();
        assertThat(vo.contentHtml()).isEqualTo("<p>缓存正文</p>");
        assertThat(vo.chapterId()).isEqualTo("50");
        verify(sourceEngine, never()).fetchContent(any(), any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("refresh=true 绕过缓存；书源停用时返回 SOURCE_DISABLED")
    void chapterContentRefreshRejectedWhenSourceDisabled() {
        stubOwnedOnlineBook();
        when(bookSourceService.requireOwnedSource(9L, 40L)).thenReturn(source(0));
        when(chapterMapper.selectOne(any())).thenReturn(chapter());

        assertThatThrownBy(() -> service.chapterContent(9L, 100L, 50L, true))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.SOURCE_DISABLED.getCode()));
        verify(cacheService, never()).getChapter(any(), any(), any(), any());
    }

    @Test
    @DisplayName("访问其他用户书籍或不属于当前映射的章节均按不存在处理")
    void ownershipAndMappingIsolation() {
        when(libraryBookService.requireOwnedBook(100L, 9L))
                .thenThrow(new BusinessException(ReaderErrorCode.BOOK_NOT_FOUND));
        assertThatThrownBy(() -> service.detail(9L, 100L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.BOOK_NOT_FOUND.getCode()));

        when(libraryBookService.requireOwnedBook(100L, 9L)).thenReturn(onlineLibraryBook());
        when(onlineBookMapper.selectOne(any())).thenReturn(onlineBook());
        when(mappingMapper.selectOne(any())).thenReturn(mapping());
        when(chapterMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.chapterContent(9L, 100L, 999L, false))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.CHAPTER_NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("刷新目录按 chapterUrl upsert：保留已有章节 ID、更新标题/序号、软删消失章节")
    void refreshTocPreservesChapterIdsAndSoftDeletesRemoved() {
        stubOwnedOnlineBook();
        BookSource enabledSource = source(1);
        when(bookSourceService.requireOwnedSource(9L, 40L)).thenReturn(enabledSource);
        when(sourceEngine.fetchDetail(9L, enabledSource, "https://source.example.com/b/1", true, false))
                .thenReturn(new xyz.zhangxiuyan.manage.reader.source.SourceData.BookDetail(
                        "新书名", "作者", null, null, null, null, null, null));
        when(sourceEngine.fetchToc(9L, enabledSource, "https://source.example.com/b/1", true, false))
                .thenReturn(java.util.List.of(
                        new xyz.zhangxiuyan.manage.reader.source.SourceData.TocItem("第一章 改名",
                                "https://source.example.com/c/1"),
                        new xyz.zhangxiuyan.manage.reader.source.SourceData.TocItem("第二章 新章",
                                "https://source.example.com/c/2")));

        OnlineChapter existing = chapter();
        OnlineChapter removed = chapter();
        removed.setId(51L);
        removed.setChapterUrl("https://source.example.com/c/old");
        removed.setTitle("旧章节");
        removed.setOrderIndex(1);
        when(chapterMapper.selectList(any())).thenReturn(
                java.util.List.of(existing, removed),
                java.util.List.of(existing));

        service.refreshToc(9L, 100L);

        org.mockito.ArgumentCaptor<OnlineChapter> captor = org.mockito.ArgumentCaptor.forClass(OnlineChapter.class);
        verify(chapterMapper, org.mockito.Mockito.atLeast(2)).updateById(captor.capture());
        assertThat(captor.getAllValues())
                .anyMatch(c -> c.getId().equals(50L) && "第一章 改名".equals(c.getTitle()));
        assertThat(captor.getAllValues())
                .anyMatch(c -> c.getId().equals(51L) && c.getDeleted() != null && c.getDeleted() == 1);
        verify(chapterMapper).insert(any(OnlineChapter.class));
    }

    @Test
    @DisplayName("加入书架仅允许自己的启用书源，并创建 reader_book(online) + online_book + mapping")
    void addToShelfCreatesOwnerScopedRecords() {
        when(bookSourceService.requireOwnedSource(9L, 40L)).thenReturn(source(1));
        when(onlineBookMapper.insert(any(OnlineBook.class))).thenReturn(1);
        when(libraryBookMapper.insert(any(LibraryBook.class))).thenReturn(1);
        when(mappingMapper.insert(any(SourceBookMapping.class))).thenReturn(1);

        OnlineBookCreateDTO dto = new OnlineBookCreateDTO(40L, "新书", "作者", null, null, null, null,
                "/cover.jpg", "/book/1");
        var vo = service.addToShelf(9L, dto);

        assertThat(vo.title()).isEqualTo("新书");
        assertThat(vo.sourceId()).isEqualTo("40");
        assertThat(vo.sourceBookUrl()).isEqualTo("https://source.example.com/book/1");
        assertThat(vo.coverUrl()).isEqualTo("https://source.example.com/cover.jpg");
        verify(onlineBookMapper).insert(any(OnlineBook.class));
        verify(libraryBookMapper).insert(any(LibraryBook.class));
        verify(mappingMapper).insert(any(SourceBookMapping.class));
    }

    @Test
    @DisplayName("加入书架拒绝他人书源或停用书源")
    void addToShelfRejectsForeignOrDisabledSource() {
        when(bookSourceService.requireOwnedSource(9L, 41L))
                .thenThrow(new BusinessException(ReaderErrorCode.SOURCE_NOT_FOUND));
        OnlineBookCreateDTO foreign = new OnlineBookCreateDTO(41L, "书", null, null, null, null, null, null,
                "https://x.example.com/b");
        assertThatThrownBy(() -> service.addToShelf(9L, foreign))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.SOURCE_NOT_FOUND.getCode()));

        when(bookSourceService.requireOwnedSource(9L, 40L)).thenReturn(source(0));
        OnlineBookCreateDTO disabled = new OnlineBookCreateDTO(40L, "书", null, null, null, null, null, null,
                "https://source.example.com/b");
        assertThatThrownBy(() -> service.addToShelf(9L, disabled))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.SOURCE_DISABLED.getCode()));
    }
}
