package xyz.zhangxiuyan.manage.reader.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.constants.ReaderConstants;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.entity.SourceBookMapping;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceImportDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceTestDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceUpdateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceImportItemVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceImportResultVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceTestVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.mapper.BookSourceMapper;
import xyz.zhangxiuyan.manage.reader.mapper.SourceBookMappingMapper;
import xyz.zhangxiuyan.manage.reader.service.BookSourceService;
import xyz.zhangxiuyan.manage.reader.source.SourceData;
import xyz.zhangxiuyan.manage.reader.source.SourceDefinition;
import xyz.zhangxiuyan.manage.reader.source.SourceEngine;
import xyz.zhangxiuyan.manage.reader.source.SourceRuleUnsupportedDetector;
import xyz.zhangxiuyan.manage.reader.util.SourceLogSanitizer;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookSourceServiceImpl implements BookSourceService {

    private final BookSourceMapper sourceMapper;
    private final SourceBookMappingMapper mappingMapper;
    private final SourceEngine sourceEngine;
    private final ObjectMapper objectMapper;
    private final ReaderOnlineProperties properties;

    @Override
    public List<SourceVO> list(Long ownerId) {
        return sourceMapper.selectList(new LambdaQueryWrapper<BookSource>()
                        .eq(BookSource::getOwnerId, ownerId)
                        .eq(BookSource::getDeleted, ReaderConstants.NOT_DELETED)
                        .orderByDesc(BookSource::getPriority)
                        .orderByDesc(BookSource::getCreateTime))
                .stream().map(this::toVO).toList();
    }

    @Override
    public SourceVO get(Long ownerId, Long sourceId) {
        return toVO(requireOwnedSource(ownerId, sourceId));
    }

    @Override
    public BookSource requireOwnedSource(Long ownerId, Long sourceId) {
        BookSource source = sourceMapper.selectOne(new LambdaQueryWrapper<BookSource>()
                .eq(BookSource::getId, sourceId)
                .eq(BookSource::getOwnerId, ownerId)
                .eq(BookSource::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
        if (source == null) {
            throw new BusinessException(ReaderErrorCode.SOURCE_NOT_FOUND);
        }
        return source;
    }

    @Override
    @Transactional
    public SourceVO create(Long ownerId, SourceCreateDTO dto) {
        JsonNode node = parseJson(dto.rawJson());
        if (node == null || !node.isObject()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID);
        }
        SourceMeta meta = parseMeta(node);
        ensureCountAvailable(ownerId);
        if (findByUrl(ownerId, meta.bookSourceUrl()) != null) {
            throw new BusinessException(ReaderErrorCode.SOURCE_URL_EXISTS);
        }
        BookSource source = buildSource(ownerId, node, meta);
        sourceMapper.insert(source);
        return toVO(source);
    }

    @Override
    @Transactional
    public SourceVO update(Long ownerId, Long sourceId, SourceUpdateDTO dto) {
        BookSource source = requireOwnedSource(ownerId, sourceId);
        LocalDateTime now = LocalDateTime.now();
        if (dto.rawJson() != null && !dto.rawJson().isBlank()) {
            if (dto.rawJson().getBytes(StandardCharsets.UTF_8).length > properties.getImportMaxBytes()) {
                throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_TOO_LARGE);
            }
            JsonNode node = parseJson(dto.rawJson());
            if (node == null || !node.isObject()) {
                throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID);
            }
            SourceMeta meta = parseMeta(node);
            BookSource duplicate = findByUrl(ownerId, meta.bookSourceUrl());
            if (duplicate != null && !duplicate.getId().equals(sourceId)) {
                throw new BusinessException(ReaderErrorCode.SOURCE_URL_EXISTS);
            }
            String rawJson = node.toString();
            source.setRawJson(rawJson);
            source.setSourceVersion(DigestUtils.sha256Hex(rawJson));
            source.setName(meta.name());
            source.setBookSourceUrl(meta.bookSourceUrl());
            source.setGroupName(meta.groupName());
            source.setPriority(meta.priority());
            source.setEnabled(meta.enabled());
        }
        if (dto.name() != null) {
            if (dto.name().isBlank()) {
                throw new BusinessException(ReaderErrorCode.SOURCE_NAME_REQUIRED);
            }
            source.setName(dto.name().trim());
        }
        if (dto.groupName() != null) {
            source.setGroupName(dto.groupName().isBlank() ? null : dto.groupName().trim());
        }
        if (dto.priority() != null) {
            source.setPriority(dto.priority());
        }
        if (dto.enabled() != null) {
            if (dto.enabled() != 0 && dto.enabled() != 1) {
                throw new BusinessException(ReaderErrorCode.SOURCE_TEST_INVALID);
            }
            source.setEnabled(dto.enabled());
        }
        source.setUpdateTime(now);
        sourceMapper.updateById(source);
        return toVO(source);
    }

    @Override
    @Transactional
    public void delete(Long ownerId, Long sourceId) {
        requireOwnedSource(ownerId, sourceId);
        Long refCount = mappingMapper.selectCount(new LambdaQueryWrapper<SourceBookMapping>()
                .eq(SourceBookMapping::getOwnerId, ownerId)
                .eq(SourceBookMapping::getSourceId, sourceId)
                .eq(SourceBookMapping::getDeleted, ReaderConstants.NOT_DELETED));
        if (refCount != null && refCount > 0) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IN_USE);
        }
        sourceMapper.update(null, new LambdaUpdateWrapper<BookSource>()
                .set(BookSource::getDeleted, ReaderConstants.DELETED)
                .set(BookSource::getUpdateTime, LocalDateTime.now())
                .eq(BookSource::getId, sourceId)
                .eq(BookSource::getOwnerId, ownerId)
                .eq(BookSource::getDeleted, ReaderConstants.NOT_DELETED));
    }

    @Override
    @Transactional
    public SourceImportResultVO importSources(Long ownerId, SourceImportDTO dto) {
        String json = dto.json() == null ? "" : dto.json();
        if (json.isBlank()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID);
        }
        if (json.getBytes(StandardCharsets.UTF_8).length > properties.getImportMaxBytes()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_TOO_LARGE);
        }
        JsonNode root = parseJson(json);
        if (root == null) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID);
        }
        List<JsonNode> nodes = new ArrayList<>();
        if (root.isArray()) {
            root.forEach(nodes::add);
        } else if (root.isObject()) {
            nodes.add(root);
        } else {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID);
        }
        if (nodes.isEmpty()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID);
        }
        if (nodes.size() > properties.getImportMaxSources()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_TOO_LARGE);
        }

        boolean overwrite = dto.overwrite();
        int created = 0;
        int skipped = 0;
        int overwritten = 0;
        int failed = 0;
        List<SourceImportItemVO> items = new ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            JsonNode node = nodes.get(i);
            if (node == null || !node.isObject()) {
                failed++;
                items.add(new SourceImportItemVO(i, null, null, "failed", List.of(), "invalid source object"));
                continue;
            }
            String url = text(node, "bookSourceUrl");
            String rawName = text(node, "bookSourceName");
            List<String> warnings = SourceRuleUnsupportedDetector.warnings(node);
            if (url == null) {
                failed++;
                items.add(new SourceImportItemVO(i, rawName, null, "failed", warnings, "bookSourceUrl is required"));
                continue;
            }
            SourceMeta meta;
            try {
                meta = parseMeta(node);
            } catch (BusinessException e) {
                failed++;
                items.add(new SourceImportItemVO(i, rawName, url, "failed", warnings, "invalid source metadata"));
                continue;
            }
            BookSource existing = findByUrl(ownerId, meta.bookSourceUrl());
            try {
                if (existing != null) {
                    if (overwrite) {
                        applyMeta(existing, node, meta);
                        existing.setUpdateTime(LocalDateTime.now());
                        sourceMapper.updateById(existing);
                        overwritten++;
                        items.add(new SourceImportItemVO(i, meta.name(), meta.bookSourceUrl(), "overwritten", warnings, null));
                    } else {
                        skipped++;
                        items.add(new SourceImportItemVO(i, meta.name(), meta.bookSourceUrl(), "skipped", warnings, null));
                    }
                    continue;
                }
                Long activeCount = activeSourceCount(ownerId);
                if (activeCount != null && activeCount >= properties.getMaxSourcesPerUser()) {
                    failed++;
                    items.add(new SourceImportItemVO(i, meta.name(), meta.bookSourceUrl(), "failed", warnings,
                            "per-user source limit exceeded"));
                    continue;
                }
                BookSource source = buildSource(ownerId, node, meta);
                sourceMapper.insert(source);
                created++;
                items.add(new SourceImportItemVO(i, meta.name(), meta.bookSourceUrl(), "created", warnings, null));
            } catch (Exception e) {
                failed++;
                items.add(new SourceImportItemVO(i, meta.name(), meta.bookSourceUrl(), "failed", warnings,
                        "persist failed: " + e.getClass().getSimpleName()));
            }
        }
        return new SourceImportResultVO(created, skipped, overwritten, failed, items);
    }

    @Override
    public List<JsonNode> exportSources(Long ownerId, List<Long> ids) {
        List<JsonNode> result = new ArrayList<>();
        for (Long id : ids) {
            BookSource source = requireOwnedSource(ownerId, id);
            JsonNode node = parseJson(source.getRawJson());
            if (node != null) {
                result.add(node);
            }
        }
        return result;
    }

    @Override
    public JsonNode exportSource(Long ownerId, Long sourceId) {
        BookSource source = requireOwnedSource(ownerId, sourceId);
        JsonNode node = parseJson(source.getRawJson());
        if (node == null) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID);
        }
        return node;
    }

    @Override
    public SourceTestVO test(Long ownerId, Long sourceId, SourceTestDTO dto) {
        BookSource source = requireOwnedSource(ownerId, sourceId);
        String operation = dto.operation() == null ? "" : dto.operation().trim().toLowerCase(Locale.ROOT);
        long start = System.currentTimeMillis();
        SourceDefinition definition;
        try {
            definition = SourceDefinition.parse(source.getRawJson(), objectMapper);
        } catch (Exception e) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID);
        }
        List<String> diagnostics = new ArrayList<>();
        diagnostics.add("baseUrl=" + SourceLogSanitizer.sanitizeUrl(definition.bookSourceUrl));
        diagnostics.add("headers=" + SourceLogSanitizer.sanitizeHeaders(definition.headers));
        try {
            Object result = switch (operation) {
                case "search" -> runTestSearch(ownerId, source, definition, dto.keyword());
                case "detail" -> runTestDetail(ownerId, source, definition, dto.keyword(), dto.bookUrl());
                case "toc" -> runTestToc(ownerId, source, definition, dto.keyword(), dto.bookUrl());
                case "content" -> runTestContent(ownerId, source, definition, dto.keyword(), dto.bookUrl(), dto.chapterUrl());
                default -> throw new BusinessException(ReaderErrorCode.SOURCE_TEST_INVALID, "unknown operation");
            };
            diagnostics.add("ok");
            return new SourceTestVO(true, operation, System.currentTimeMillis() - start,
                    null, result, diagnostics, null, null);
        } catch (BusinessException e) {
            String error = SourceLogSanitizer.sanitizeMessage(e.getMessage());
            diagnostics.add("error=" + error);
            return new SourceTestVO(false, operation, System.currentTimeMillis() - start,
                    null, null, diagnostics, error, e.getCode());
        }
    }

    private Object runTestSearch(Long ownerId, BookSource source, SourceDefinition def, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_TEST_INVALID, "keyword required for search");
        }
        List<SourceData.SearchItem> items = sourceEngine.search(ownerId, source, keyword, 1, true);
        List<Map<String, Object>> list = new ArrayList<>();
        for (SourceData.SearchItem item : items) {
            if (list.size() >= 20) {
                break;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("bookName", item.bookName());
            map.put("author", item.author());
            map.put("kind", item.kind());
            map.put("wordCount", item.wordCount());
            map.put("lastChapter", item.lastChapter());
            map.put("coverUrl", item.coverUrl());
            map.put("bookUrl", item.bookUrl());
            list.add(map);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", items.size());
        result.put("items", list);
        return result;
    }

    private Object runTestDetail(Long ownerId, BookSource source, SourceDefinition def,
                                 String keyword, String bookUrl) {
        String target = bookUrl != null && !bookUrl.isBlank() ? bookUrl : firstSearchBookUrl(ownerId, source, def, keyword);
        if (target == null) {
            throw new BusinessException(ReaderErrorCode.SOURCE_TEST_INVALID, "bookUrl required");
        }
        SourceData.BookDetail detail = sourceEngine.fetchDetail(ownerId, source, target, true, true);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", detail.name());
        result.put("author", detail.author());
        result.put("kind", detail.kind());
        result.put("wordCount", detail.wordCount());
        result.put("intro", detail.intro());
        result.put("coverUrl", detail.coverUrl());
        result.put("tocUrl", detail.tocUrl());
        result.put("lastChapter", detail.lastChapter());
        return result;
    }

    private Object runTestToc(Long ownerId, BookSource source, SourceDefinition def,
                              String keyword, String bookUrl) {
        String target = bookUrl != null && !bookUrl.isBlank() ? bookUrl : firstSearchBookUrl(ownerId, source, def, keyword);
        if (target == null) {
            throw new BusinessException(ReaderErrorCode.SOURCE_TEST_INVALID, "bookUrl required");
        }
        List<SourceData.TocItem> chapters = sourceEngine.fetchToc(ownerId, source, target, true, true);
        List<Map<String, Object>> list = new ArrayList<>();
        for (SourceData.TocItem item : chapters) {
            if (list.size() >= 100) {
                break;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("title", item.title());
            map.put("url", item.url());
            list.add(map);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", chapters.size());
        result.put("chapters", list);
        return result;
    }

    private Object runTestContent(Long ownerId, BookSource source, SourceDefinition def,
                                  String keyword, String bookUrl, String chapterUrl) {
        String targetChapter = chapterUrl;
        if (targetChapter == null || targetChapter.isBlank()) {
            String targetBook = bookUrl != null && !bookUrl.isBlank()
                    ? bookUrl : firstSearchBookUrl(ownerId, source, def, keyword);
            if (targetBook == null) {
                throw new BusinessException(ReaderErrorCode.SOURCE_TEST_INVALID, "chapterUrl required");
            }
            List<SourceData.TocItem> chapters = sourceEngine.fetchToc(ownerId, source, targetBook, true, true);
            if (!chapters.isEmpty()) {
                targetChapter = chapters.get(0).url();
            }
        }
        if (targetChapter == null || targetChapter.isBlank()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_TEST_INVALID, "chapterUrl required");
        }
        String html = sourceEngine.fetchContent(ownerId, source, targetChapter, true);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("chapterUrl", targetChapter);
        result.put("contentLength", html == null ? 0 : html.length());
        String preview = html == null ? "" : html;
        result.put("contentPreview", preview.length() > 2000 ? preview.substring(0, 2000) + "…" : preview);
        return result;
    }

    private String firstSearchBookUrl(Long ownerId, BookSource source, SourceDefinition def, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        List<SourceData.SearchItem> items = sourceEngine.search(ownerId, source, keyword, 1, true);
        return items.isEmpty() ? null : items.get(0).bookUrl();
    }

    // ---------------------------------------------------------------- helpers

    private BookSource findByUrl(Long ownerId, String bookSourceUrl) {
        if (bookSourceUrl == null) {
            return null;
        }
        return sourceMapper.selectOne(new LambdaQueryWrapper<BookSource>()
                .eq(BookSource::getOwnerId, ownerId)
                .eq(BookSource::getBookSourceUrl, bookSourceUrl)
                .eq(BookSource::getDeleted, ReaderConstants.NOT_DELETED)
                .last("LIMIT 1"));
    }

    private Long activeSourceCount(Long ownerId) {
        return sourceMapper.selectCount(new LambdaQueryWrapper<BookSource>()
                .eq(BookSource::getOwnerId, ownerId)
                .eq(BookSource::getDeleted, ReaderConstants.NOT_DELETED));
    }

    private void ensureCountAvailable(Long ownerId) {
        Long count = activeSourceCount(ownerId);
        if (count != null && count >= properties.getMaxSourcesPerUser()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_LIMIT_EXCEEDED);
        }
    }

    private BookSource buildSource(Long ownerId, JsonNode node, SourceMeta meta) {
        BookSource source = new BookSource();
        source.setOwnerId(ownerId);
        source.setDeleted(ReaderConstants.NOT_DELETED);
        applyMeta(source, node, meta);
        return source;
    }

    private void applyMeta(BookSource source, JsonNode node, SourceMeta meta) {
        String rawJson = node.toString();
        source.setName(meta.name());
        source.setBookSourceUrl(meta.bookSourceUrl());
        source.setGroupName(meta.groupName());
        source.setPriority(meta.priority());
        source.setEnabled(meta.enabled());
        source.setRawJson(rawJson);
        source.setSourceVersion(DigestUtils.sha256Hex(rawJson));
    }

    private SourceMeta parseMeta(JsonNode node) {
        SourceDefinition definition;
        try {
            definition = SourceDefinition.fromJson(node, objectMapper);
        } catch (Exception e) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID);
        }
        String url = definition.bookSourceUrl;
        if (url == null || url.isBlank()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_URL_REQUIRED);
        }
        String name = definition.name;
        if (name == null || name.isBlank()) {
            name = url;
        }
        if (name.length() > 200) {
            name = name.substring(0, 200);
        }
        String group = definition.groupName == null ? null
                : (definition.groupName.length() > 128 ? definition.groupName.substring(0, 128) : definition.groupName);
        int priority = definition.priority;
        int enabled = definition.enabled ? 1 : 0;
        return new SourceMeta(name, url, group, priority, enabled);
    }

    private JsonNode parseJson(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text == null || text.isBlank() ? null : text.trim();
    }

    private SourceVO toVO(BookSource source) {
        List<String> warnings;
        try {
            JsonNode node = objectMapper.readTree(source.getRawJson());
            warnings = SourceRuleUnsupportedDetector.warnings(node);
        } catch (Exception e) {
            warnings = List.of("invalid_json");
        }
        return new SourceVO(
                String.valueOf(source.getId()),
                source.getName(),
                source.getBookSourceUrl(),
                source.getGroupName(),
                source.getPriority() == null ? 0 : source.getPriority(),
                source.getEnabled() == null ? 0 : source.getEnabled(),
                source.getSourceVersion(),
                source.getRawJson(),
                warnings,
                source.getCreateTime(),
                source.getUpdateTime());
    }

    private record SourceMeta(String name, String bookSourceUrl, String groupName, int priority, int enabled) {
    }
}
