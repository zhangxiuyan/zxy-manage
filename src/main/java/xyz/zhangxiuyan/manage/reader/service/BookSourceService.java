package xyz.zhangxiuyan.manage.reader.service;

import com.fasterxml.jackson.databind.JsonNode;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceImportDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceTestDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceUpdateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceImportResultVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceTestVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceVO;

import java.util.List;

public interface BookSourceService {

    List<SourceVO> list(Long ownerId);

    SourceVO get(Long ownerId, Long sourceId);

    BookSource requireOwnedSource(Long ownerId, Long sourceId);

    SourceVO create(Long ownerId, SourceCreateDTO dto);

    SourceVO update(Long ownerId, Long sourceId, SourceUpdateDTO dto);

    void delete(Long ownerId, Long sourceId);

    SourceImportResultVO importSources(Long ownerId, SourceImportDTO dto);

    List<JsonNode> exportSources(Long ownerId, List<Long> ids);

    JsonNode exportSource(Long ownerId, Long sourceId);

    SourceTestVO test(Long ownerId, Long sourceId, SourceTestDTO dto);
}
