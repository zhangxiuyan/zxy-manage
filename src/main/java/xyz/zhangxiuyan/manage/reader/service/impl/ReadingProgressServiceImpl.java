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
import xyz.zhangxiuyan.manage.reader.entity.ReadingProgress;
import xyz.zhangxiuyan.manage.reader.entity.dto.ProgressSaveDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ProgressSaveVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ReadingProgressVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.mapper.ReadingProgressMapper;
import xyz.zhangxiuyan.manage.reader.service.LibraryBookService;
import xyz.zhangxiuyan.manage.reader.service.ReadingProgressService;
import xyz.zhangxiuyan.manage.reader.util.ReaderLocationCodec;

import java.time.LocalDateTime;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReadingProgressServiceImpl implements ReadingProgressService {

    private final ReadingProgressMapper progressMapper;
    private final LibraryBookService libraryBookService;
    private final ObjectMapper objectMapper;

    @Override
    public ReadingProgressVO get(Long bookId, Long userId) {
        libraryBookService.requireOwnedBook(bookId, userId);
        ReadingProgress progress = findActive(bookId, userId);
        return progress == null ? null : toVO(progress);
    }

    @Override
    @Transactional
    public ProgressSaveVO save(Long bookId, Long userId, ProgressSaveDTO dto) {
        libraryBookService.requireOwnedBook(bookId, userId);
        ReaderLocationCodec.validate(dto.locationType(), dto.location());

        String locationJson = dto.location().toString();
        if (locationJson.length() > ReaderConstants.MAX_LOCATION_JSON_LENGTH) {
            throw new BusinessException(ReaderErrorCode.PROGRESS_LOCATION_TOO_LARGE);
        }
        Double percentage = normalizePercentage(dto.percentage());
        int expectedVersion = dto.version() == null ? 0 : dto.version();

        ReadingProgress existing = findActive(bookId, userId);
        if (existing == null) {
            if (expectedVersion != 0) {
                return new ProgressSaveVO(false, null);
            }
            ReadingProgress created = new ReadingProgress();
            created.setUserId(userId);
            created.setBookId(bookId);
            created.setLocationType(dto.locationType());
            created.setLocationJson(locationJson);
            created.setPercentage(percentage);
            created.setVersion(1);
            created.setDeleted(ReaderConstants.NOT_DELETED);
            progressMapper.insert(created);
            return new ProgressSaveVO(true, toVO(created));
        }

        if (!Objects.equals(existing.getVersion(), expectedVersion)) {
            return new ProgressSaveVO(false, toVO(existing));
        }

        int newVersion = existing.getVersion() + 1;
        LocalDateTime now = LocalDateTime.now();
        int updated = progressMapper.update(null, new LambdaUpdateWrapper<ReadingProgress>()
                .set(ReadingProgress::getLocationType, dto.locationType())
                .set(ReadingProgress::getLocationJson, locationJson)
                .set(ReadingProgress::getPercentage, percentage)
                .set(ReadingProgress::getVersion, newVersion)
                .set(ReadingProgress::getUpdateTime, now)
                .eq(ReadingProgress::getId, existing.getId())
                .eq(ReadingProgress::getVersion, expectedVersion)
                .eq(ReadingProgress::getDeleted, ReaderConstants.NOT_DELETED));
        if (updated == 0) {
            // 并发写入：重新读取权威状态返回冲突
            ReadingProgress latest = findActive(bookId, userId);
            return new ProgressSaveVO(false, latest == null ? null : toVO(latest));
        }
        existing.setLocationType(dto.locationType());
        existing.setLocationJson(locationJson);
        existing.setPercentage(percentage);
        existing.setVersion(newVersion);
        existing.setUpdateTime(now);
        return new ProgressSaveVO(true, toVO(existing));
    }

    private ReadingProgress findActive(Long bookId, Long userId) {
        return progressMapper.selectOne(new LambdaQueryWrapper<ReadingProgress>()
                .eq(ReadingProgress::getUserId, userId)
                .eq(ReadingProgress::getBookId, bookId)
                .eq(ReadingProgress::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
    }

    private ReadingProgressVO toVO(ReadingProgress progress) {
        JsonNode location = null;
        if (progress.getLocationJson() != null && !progress.getLocationJson().isBlank()) {
            try {
                location = objectMapper.readTree(progress.getLocationJson());
            } catch (Exception e) {
                log.warn("Invalid stored progress location JSON: id={}", progress.getId());
            }
        }
        return new ReadingProgressVO(
                progress.getLocationType(),
                location,
                progress.getPercentage(),
                progress.getVersion(),
                progress.getUpdateTime());
    }

    private Double normalizePercentage(Double percentage) {
        if (percentage == null || percentage.isNaN() || percentage.isInfinite()) {
            return null;
        }
        return Math.max(0d, Math.min(100d, percentage));
    }
}
