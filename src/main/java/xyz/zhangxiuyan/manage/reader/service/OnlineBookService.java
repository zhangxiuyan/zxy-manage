package xyz.zhangxiuyan.manage.reader.service;

import xyz.zhangxiuyan.manage.reader.entity.dto.ChangeSourceApplyDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.ChangeSourceMatchDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.OnlineBookCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ChangeSourceMatchVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ChapterContentVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.OnlineBookVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.OnlineTocVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SearchResponseVO;

public interface OnlineBookService {

    OnlineBookVO addToShelf(Long ownerId, OnlineBookCreateDTO dto);

    OnlineBookVO detail(Long ownerId, Long bookId);

    OnlineTocVO getToc(Long ownerId, Long bookId);

    OnlineTocVO refreshToc(Long ownerId, Long bookId);

    ChapterContentVO chapterContent(Long ownerId, Long bookId, Long chapterId, boolean refresh);

    SearchResponseVO changeSourceSearch(Long ownerId, Long bookId, String keyword);

    ChangeSourceMatchVO matchChangeSource(Long ownerId, Long bookId, ChangeSourceMatchDTO dto);

    ChangeSourceMatchVO applyChangeSource(Long ownerId, Long bookId, ChangeSourceApplyDTO dto);
}
