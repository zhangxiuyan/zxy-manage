package xyz.zhangxiuyan.manage.reader.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.constants.ReaderConstants;
import xyz.zhangxiuyan.manage.reader.entity.ReadingBookmark;
import xyz.zhangxiuyan.manage.reader.entity.dto.BookmarkCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ReadingBookmarkVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.mapper.ReadingBookmarkMapper;
import xyz.zhangxiuyan.manage.reader.service.LibraryBookService;
import xyz.zhangxiuyan.manage.reader.service.ReadingBookmarkService;
import xyz.zhangxiuyan.manage.reader.util.ReaderLocationCodec;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReadingBookmarkServiceImpl implements ReadingBookmarkService {

    private final ReadingBookmarkMapper bookmarkMapper;
    private final LibraryBookService libraryBookService;
    private final ObjectMapper objectMapper;

    @Override
    public List<ReadingBookmarkVO> list(Long bookId, Long userId) {
        libraryBookService.requireOwnedBook(bookId, userId);
        return bookmarkMapper.selectList(new LambdaQueryWrapper<ReadingBookmark>()
                        .eq(ReadingBookmark::getUserId, userId)
                        .eq(ReadingBookmark::getBookId, bookId)
                        .eq(ReadingBookmark::getDeleted, ReaderConstants.NOT_DELETED)
                        .orderByDesc(ReadingBookmark::getCreateTime))
                .stream().map(this::toVO).toList();
    }

    @Override
    @Transactional
    public ReadingBookmarkVO create(Long bookId, Long userId, BookmarkCreateDTO dto) {
        libraryBookService.requireOwnedBook(bookId, userId);
        ReaderLocationCodec.validate(dto.locationType(), dto.location());
        String locationJson = dto.location().toString();
        if (locationJson.length() > ReaderConstants.MAX_LOCATION_JSON_LENGTH) {
            throw new BusinessException(ReaderErrorCode.PROGRESS_LOCATION_TOO_LARGE);
        }
        String note = dto.note() == null || dto.note().isBlank() ? null : dto.note().trim();

        ReadingBookmark bookmark = new ReadingBookmark();
        bookmark.setUserId(userId);
        bookmark.setBookId(bookId);
        bookmark.setLocationType(dto.locationType());
        bookmark.setLocationJson(locationJson);
        bookmark.setNote(note);
        bookmark.setDeleted(ReaderConstants.NOT_DELETED);
        bookmarkMapper.insert(bookmark);
        return toVO(bookmark);
    }

    @Override
    @Transactional
    public void delete(Long bookId, Long bookmarkId, Long userId) {
        libraryBookService.requireOwnedBook(bookId, userId);
        ReadingBookmark bookmark = bookmarkMapper.selectOne(new LambdaQueryWrapper<ReadingBookmark>()
                .eq(ReadingBookmark::getId, bookmarkId)
                .eq(ReadingBookmark::getBookId, bookId)
                .eq(ReadingBookmark::getUserId, userId)
                .eq(ReadingBookmark::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
        if (bookmark == null) {
            throw new BusinessException(ReaderErrorCode.BOOKMARK_NOT_FOUND);
        }
        bookmarkMapper.update(null, new LambdaUpdateWrapper<ReadingBookmark>()
                .set(ReadingBookmark::getDeleted, ReaderConstants.DELETED)
                .set(ReadingBookmark::getUpdateTime, LocalDateTime.now())
                .eq(ReadingBookmark::getId, bookmarkId)
                .eq(ReadingBookmark::getUserId, userId)
                .eq(ReadingBookmark::getDeleted, ReaderConstants.NOT_DELETED));
    }

    private ReadingBookmarkVO toVO(ReadingBookmark bookmark) {
        JsonNode location = null;
        try {
            location = bookmark.getLocationJson() == null ? null : objectMapper.readTree(bookmark.getLocationJson());
        } catch (Exception e) {
            log.warn("Invalid stored bookmark location JSON: id={}", bookmark.getId());
        }
        return new ReadingBookmarkVO(
                String.valueOf(bookmark.getId()),
                String.valueOf(bookmark.getBookId()),
                bookmark.getLocationType(),
                location,
                bookmark.getNote(),
                bookmark.getCreateTime());
    }
}
