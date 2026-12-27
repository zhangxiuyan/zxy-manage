package xyz.zhangxiuyan.manage.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import xyz.zhangxiuyan.manage.entity.SysBookmark;
import xyz.zhangxiuyan.manage.entity.dto.SysBookmarkDTO;
import xyz.zhangxiuyan.manage.entity.dto.SysBookmarkMoveDTO;
import xyz.zhangxiuyan.manage.entity.vo.SysBookmarkVO;

import java.util.List;

public interface SysBookmarkService extends IService<SysBookmark> {

    IPage<SysBookmarkVO> queryBookmarkPage(SysBookmarkDTO dto, Long userId);

    List<SysBookmarkVO> queryBookmarkTree(Long userId);

    void createBookmark(SysBookmarkVO vo, Long userId);

    void updateBookmark(Long id, SysBookmarkVO vo, Long userId);

    void deleteBookmark(Long id, Long userId);

    void moveBookmark(Long id, SysBookmarkMoveDTO dto, Long userId);
}
