package xyz.zhangxiuyan.manage.book.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.book.constants.BookConstants;
import xyz.zhangxiuyan.manage.book.entity.BookTag;
import xyz.zhangxiuyan.manage.book.entity.BookTransactionTag;
import xyz.zhangxiuyan.manage.book.entity.dto.TagSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.TagVO;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookTagMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTransactionTagMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.book.service.TagService;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TagServiceImpl implements TagService {

    private final BookTagMapper tagMapper;
    private final BookTransactionTagMapper transactionTagMapper;
    private final BookMemberService bookMemberService;

    @Override
    public List<TagVO> list(Long bookId, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        return tagMapper.selectList(new LambdaQueryWrapper<BookTag>()
                        .eq(BookTag::getBookId, bookId)
                        .eq(BookTag::getDeleted, BookConstants.NOT_DELETED)
                        .orderByAsc(BookTag::getCreateTime)
                        .orderByAsc(BookTag::getId))
                .stream()
                .map(TagServiceImpl::toVO)
                .toList();
    }

    @Override
    public void create(Long bookId, TagSaveDTO dto, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        String name = dto.name().trim();
        ensureNameUnique(bookId, name, null);

        BookTag tag = new BookTag();
        tag.setBookId(bookId);
        tag.setName(name);
        tag.setColor(dto.color());
        tag.setDeleted(BookConstants.NOT_DELETED);
        tagMapper.insert(tag);
    }

    @Override
    public void update(Long bookId, Long tagId, TagSaveDTO dto, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        requireTag(bookId, tagId);
        String name = dto.name().trim();
        ensureNameUnique(bookId, name, tagId);

        tagMapper.update(null, new LambdaUpdateWrapper<BookTag>()
                .set(BookTag::getName, name)
                .set(BookTag::getColor, dto.color())
                .set(BookTag::getUpdateTime, LocalDateTime.now())
                .eq(BookTag::getId, tagId)
                .eq(BookTag::getBookId, bookId)
                .eq(BookTag::getDeleted, BookConstants.NOT_DELETED));
    }

    @Override
    public void delete(Long bookId, Long tagId, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        requireTag(bookId, tagId);

        Long references = transactionTagMapper.selectCount(new LambdaQueryWrapper<BookTransactionTag>()
                .eq(BookTransactionTag::getTagId, tagId));
        if (references != null && references > 0) {
            throw new BusinessException(BookErrorCode.TAG_IN_USE);
        }

        tagMapper.update(null, new LambdaUpdateWrapper<BookTag>()
                .set(BookTag::getDeleted, BookConstants.DELETED)
                .set(BookTag::getUpdateTime, LocalDateTime.now())
                .eq(BookTag::getId, tagId)
                .eq(BookTag::getBookId, bookId)
                .eq(BookTag::getDeleted, BookConstants.NOT_DELETED));
    }

    private BookTag requireTag(Long bookId, Long tagId) {
        BookTag tag = tagMapper.selectOne(new LambdaQueryWrapper<BookTag>()
                .eq(BookTag::getId, tagId)
                .eq(BookTag::getBookId, bookId)
                .eq(BookTag::getDeleted, BookConstants.NOT_DELETED));
        if (tag == null) {
            throw new BusinessException(BookErrorCode.TAG_NOT_FOUND);
        }
        return tag;
    }

    private void ensureNameUnique(Long bookId, String name, Long excludeId) {
        LambdaQueryWrapper<BookTag> wrapper = new LambdaQueryWrapper<BookTag>()
                .eq(BookTag::getBookId, bookId)
                .eq(BookTag::getName, name)
                .eq(BookTag::getDeleted, BookConstants.NOT_DELETED);
        if (excludeId != null) {
            wrapper.ne(BookTag::getId, excludeId);
        }
        Long count = tagMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(BookErrorCode.TAG_NAME_EXISTS);
        }
    }

    private static TagVO toVO(BookTag tag) {
        return new TagVO(String.valueOf(tag.getId()), tag.getName(), tag.getColor());
    }
}
