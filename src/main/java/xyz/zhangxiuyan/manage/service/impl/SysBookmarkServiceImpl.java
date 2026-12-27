package xyz.zhangxiuyan.manage.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.entity.SysBookmark;
import xyz.zhangxiuyan.manage.entity.dto.SysBookmarkDTO;
import xyz.zhangxiuyan.manage.entity.dto.SysBookmarkMoveDTO;
import xyz.zhangxiuyan.manage.entity.vo.SysBookmarkVO;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.mapper.SysBookmarkMapper;
import xyz.zhangxiuyan.manage.service.FileStorageService;
import xyz.zhangxiuyan.manage.service.SysBookmarkService;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class SysBookmarkServiceImpl extends ServiceImpl<SysBookmarkMapper, SysBookmark> implements SysBookmarkService {

    @Resource
    private FileStorageService fileStorageService;

    @Override
    public IPage<SysBookmarkVO> queryBookmarkPage(SysBookmarkDTO dto, Long userId) {
        if (dto.getPageNum() == null || dto.getPageSize() == null) {
            throw new IllegalArgumentException("Page number and page size can not be null");
        }
        Page<SysBookmark> page = new Page<>(dto.getPageNum(), dto.getPageSize());
        LambdaQueryWrapper<SysBookmark> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SysBookmark::getDeleteMark, (short) 0)
                .eq(SysBookmark::getUserId, userId);

        if (dto.getType() != null) {
            wrapper.eq(SysBookmark::getType, dto.getType());
        }
        if (dto.getParentId() != null) {
            wrapper.eq(SysBookmark::getParentId, dto.getParentId());
        }
        if (StringUtils.isNotBlank(dto.getSearchValue())) {
            wrapper.and(w -> w
                    .like(SysBookmark::getTitle, dto.getSearchValue())
                    .or()
                    .like(SysBookmark::getUrl, dto.getSearchValue()));
        }
        wrapper.orderByAsc(SysBookmark::getSort).orderByDesc(SysBookmark::getCreateTime);

        page = page(page, wrapper);

        Page<SysBookmarkVO> result = new Page<>();
        BeanUtils.copyProperties(page, result);
        List<SysBookmarkVO> vos = page.getRecords().stream().map(e -> {
            SysBookmarkVO vo = new SysBookmarkVO();
            BeanUtils.copyProperties(e, vo);
            return vo;
        }).collect(Collectors.toList());
        result.setRecords(vos);
        return result;
    }

    @Override
    public List<SysBookmarkVO> queryBookmarkTree(Long userId) {
        LambdaQueryWrapper<SysBookmark> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SysBookmark::getDeleteMark, (short) 0)
                .eq(SysBookmark::getUserId, userId)
                .orderByAsc(SysBookmark::getSort);

        List<SysBookmark> bookmarks = list(wrapper);
        List<SysBookmarkVO> vos = bookmarks.stream().map(e -> {
            SysBookmarkVO vo = new SysBookmarkVO();
            BeanUtils.copyProperties(e, vo);
            return vo;
        }).collect(Collectors.toList());

        return buildTree(vos);
    }

    @Override
    public void createBookmark(SysBookmarkVO vo, Long userId) {
        if (vo == null || StringUtils.isBlank(vo.getTitle())) {
            throw new BusinessException("business.bookmark.title.required");
        }
        if (vo.getType() != null && vo.getType() == 1 && StringUtils.isBlank(vo.getUrl())) {
            throw new BusinessException("business.bookmark.url.required");
        }

        if (vo.getParentId() != null && vo.getParentId() != 0) {
            validateParentFolder(vo.getParentId(), userId);
        }

        SysBookmark bookmark = new SysBookmark();
        BeanUtils.copyProperties(vo, bookmark);
        bookmark.setUserId(userId);
        bookmark.setDeleteMark((short) 0);
        if (bookmark.getSort() == null) {
            bookmark.setSort(0);
        }
        if (bookmark.getType() == null) {
            bookmark.setType((short) 0);
        }
        if (bookmark.getType() == 0) {
            bookmark.setUrl(null);
        }

        if (!save(bookmark)) {
            throw new BusinessException("business.bookmark.save.failed");
        }
    }

    @Override
    public void updateBookmark(Long id, SysBookmarkVO vo, Long userId) {
        if (id == null) {
            throw new IllegalArgumentException("Bookmark id cannot be null");
        }
        SysBookmark existing = getOne(new LambdaQueryWrapper<SysBookmark>()
                .eq(SysBookmark::getId, id)
                .eq(SysBookmark::getUserId, userId)
                .eq(SysBookmark::getDeleteMark, (short) 0));
        if (existing == null) {
            throw new BusinessException("business.bookmark.not.found");
        }

        if (StringUtils.isNotBlank(vo.getIcon()) && !vo.getIcon().equals(existing.getIcon())) {
            fileStorageService.delete(existing.getIcon());
        }

        SysBookmark update = new SysBookmark();
        update.setId(id);
        update.setTitle(vo.getTitle());
        update.setUrl(vo.getUrl());
        update.setIcon(vo.getIcon());
        update.setDescription(vo.getDescription());
        update.setSort(vo.getSort());

        if (!updateById(update)) {
            throw new BusinessException("business.bookmark.update.failed");
        }
    }

    @Override
    public void deleteBookmark(Long id, Long userId) {
        if (id == null) {
            throw new IllegalArgumentException("Bookmark id cannot be null");
        }
        SysBookmark existing = getOne(new LambdaQueryWrapper<SysBookmark>()
                .eq(SysBookmark::getId, id)
                .eq(SysBookmark::getUserId, userId)
                .eq(SysBookmark::getDeleteMark, (short) 0));
        if (existing == null) {
            throw new BusinessException("business.bookmark.not.found");
        }

        List<String> iconsToDelete = new ArrayList<>();
        Queue<Long> queue = new LinkedList<>();
        queue.add(id);

        while (!queue.isEmpty()) {
            Long parentId = queue.poll();
            LambdaQueryWrapper<SysBookmark> childQuery = new LambdaQueryWrapper<>();
            childQuery.eq(SysBookmark::getParentId, parentId)
                    .eq(SysBookmark::getDeleteMark, (short) 0)
                    .eq(SysBookmark::getUserId, userId);
            List<SysBookmark> children = list(childQuery);
            for (SysBookmark child : children) {
                queue.add(child.getId());
                if (StringUtils.isNotBlank(child.getIcon())) {
                    iconsToDelete.add(child.getIcon());
                }
            }
            if (!children.isEmpty()) {
                List<Long> childIds = children.stream().map(SysBookmark::getId).collect(Collectors.toList());
                update(new LambdaUpdateWrapper<SysBookmark>()
                        .set(SysBookmark::getDeleteMark, (short) 1)
                        .in(SysBookmark::getId, childIds)
                        .eq(SysBookmark::getUserId, userId));
            }
        }

        update(new LambdaUpdateWrapper<SysBookmark>()
                .set(SysBookmark::getDeleteMark, (short) 1)
                .eq(SysBookmark::getId, id)
                .eq(SysBookmark::getUserId, userId));

        if (StringUtils.isNotBlank(existing.getIcon())) {
            iconsToDelete.add(existing.getIcon());
        }
        for (String icon : iconsToDelete) {
            fileStorageService.delete(icon);
        }
    }

    @Override
    public void moveBookmark(Long id, SysBookmarkMoveDTO dto, Long userId) {
        if (id == null) {
            throw new IllegalArgumentException("Bookmark id cannot be null");
        }
        SysBookmark existing = getOne(new LambdaQueryWrapper<SysBookmark>()
                .eq(SysBookmark::getId, id)
                .eq(SysBookmark::getUserId, userId)
                .eq(SysBookmark::getDeleteMark, (short) 0));
        if (existing == null) {
            throw new BusinessException("business.bookmark.not.found");
        }

        Long targetParentId = dto.getTargetParentId() != null ? dto.getTargetParentId() : 0L;

        if (targetParentId != 0) {
            validateParentFolder(targetParentId, userId);
            checkCircularMove(id, targetParentId, userId);
        }

        LambdaUpdateWrapper<SysBookmark> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.set(SysBookmark::getParentId, targetParentId)
                .eq(SysBookmark::getId, id)
                .eq(SysBookmark::getUserId, userId);

        if (dto.getTargetSort() != null) {
            updateWrapper.set(SysBookmark::getSort, dto.getTargetSort());
        }

        if (!update(updateWrapper)) {
            throw new BusinessException("business.bookmark.update.failed");
        }
    }

    private void validateParentFolder(Long parentId, Long userId) {
        SysBookmark parent = getOne(new LambdaQueryWrapper<SysBookmark>()
                .eq(SysBookmark::getId, parentId)
                .eq(SysBookmark::getUserId, userId)
                .eq(SysBookmark::getDeleteMark, (short) 0));
        if (parent == null) {
            throw new BusinessException("business.bookmark.parent.not.found");
        }
        if (parent.getType() != 0) {
            throw new BusinessException("business.bookmark.parent.not.folder");
        }
    }

    private void checkCircularMove(Long id, Long targetParentId, Long userId) {
        Set<Long> visited = new HashSet<>();
        Long checkId = targetParentId;
        while (checkId != null && checkId != 0 && !visited.contains(checkId)) {
            if (checkId.equals(id)) {
                throw new BusinessException("business.bookmark.move.circular");
            }
            visited.add(checkId);
            SysBookmark node = getOne(new LambdaQueryWrapper<SysBookmark>()
                    .eq(SysBookmark::getId, checkId)
                    .eq(SysBookmark::getUserId, userId)
                    .eq(SysBookmark::getDeleteMark, (short) 0));
            checkId = (node != null) ? node.getParentId() : null;
        }
    }

    private List<SysBookmarkVO> buildTree(List<SysBookmarkVO> allNodes) {
        Map<Long, SysBookmarkVO> nodeMap = new LinkedHashMap<>();
        for (SysBookmarkVO vo : allNodes) {
            nodeMap.put(vo.getId(), vo);
        }
        List<SysBookmarkVO> roots = new ArrayList<>();
        for (SysBookmarkVO vo : allNodes) {
            if (vo.getParentId() == null || vo.getParentId() == 0) {
                roots.add(vo);
            } else {
                SysBookmarkVO parent = nodeMap.get(vo.getParentId());
                if (parent != null) {
                    if (parent.getChildren() == null) {
                        parent.setChildren(new ArrayList<>());
                    }
                    parent.getChildren().add(vo);
                } else {
                    roots.add(vo);
                }
            }
        }
        return roots;
    }
}
