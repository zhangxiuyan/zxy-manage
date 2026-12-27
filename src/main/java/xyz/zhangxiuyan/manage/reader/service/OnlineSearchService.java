package xyz.zhangxiuyan.manage.reader.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.constants.ReaderConstants;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.entity.vo.SearchBookItemVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SearchResponseVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SearchSourceGroupVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.mapper.BookSourceMapper;
import xyz.zhangxiuyan.manage.reader.source.SourceData;
import xyz.zhangxiuyan.manage.reader.source.SourceEngine;
import xyz.zhangxiuyan.manage.reader.util.SourceLogSanitizer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 无状态多源搜索：并发查询用户全部已启用书源，deadline 到达即返回部分结果；
 * 每源最多 20 条、全局最多 100 条，按书源优先级排序，不落库。
 */
@Slf4j
@Service
public class OnlineSearchService {

    private final BookSourceMapper sourceMapper;
    private final SourceEngine sourceEngine;
    private final ReaderOnlineProperties properties;
    private final ExecutorService executor;

    public OnlineSearchService(BookSourceMapper sourceMapper, SourceEngine sourceEngine,
                               ReaderOnlineProperties properties) {
        this.sourceMapper = sourceMapper;
        this.sourceEngine = sourceEngine;
        this.properties = properties;
        int threads = Math.max(2, properties.getSearchThreadPoolSize());
        AtomicInteger index = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "reader-search-" + index.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    public SearchResponseVO search(Long ownerId, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new BusinessException(ReaderErrorCode.SEARCH_KEYWORD_REQUIRED);
        }
        String kw = keyword.trim();
        List<BookSource> sources = sourceMapper.selectList(new LambdaQueryWrapper<BookSource>()
                .eq(BookSource::getOwnerId, ownerId)
                .eq(BookSource::getEnabled, 1)
                .eq(BookSource::getDeleted, ReaderConstants.NOT_DELETED)
                .orderByDesc(BookSource::getPriority)
                .orderByAsc(BookSource::getCreateTime));
        if (sources.isEmpty()) {
            return new SearchResponseVO(List.of(), false);
        }

        int deadlineMs = Math.max(500, properties.getSearchDeadlineMs());
        long deadline = System.currentTimeMillis() + deadlineMs;
        ExecutorCompletionService<SearchSourceGroupVO> completion = new ExecutorCompletionService<>(executor);
        Map<Long, Future<SearchSourceGroupVO>> futures = new LinkedHashMap<>();
        Map<Future<SearchSourceGroupVO>, BookSource> futureToSource = new IdentityHashMap<>();
        for (BookSource source : sources) {
            Future<SearchSourceGroupVO> future = completion.submit(() -> searchSingle(ownerId, source, kw));
            futures.put(source.getId(), future);
            futureToSource.put(future, source);
        }

        Map<Long, SearchSourceGroupVO> groupsById = new HashMap<>();
        int pending = sources.size();
        while (pending > 0) {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) {
                break;
            }
            try {
                Future<SearchSourceGroupVO> future = completion.poll(left, TimeUnit.MILLISECONDS);
                if (future == null) {
                    break;
                }
                BookSource source = futureToSource.get(future);
                try {
                    SearchSourceGroupVO group = future.get();
                    if (group != null && source != null) {
                        groupsById.put(source.getId(), group);
                    }
                } catch (ExecutionException e) {
                    if (source != null) {
                        groupsById.put(source.getId(), new SearchSourceGroupVO(
                                String.valueOf(source.getId()), source.getName(), "failed", 0L,
                                "search failed", false, List.of()));
                    }
                } finally {
                    pending--;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        int capPerSource = Math.max(1, properties.getSearchMaxPerSource());
        int capTotal = Math.max(1, properties.getSearchMaxTotal());
        int remainingCap = capTotal;
        boolean truncatedOverall = false;
        List<SearchSourceGroupVO> groups = new ArrayList<>();

        for (BookSource source : sources) {
            SearchSourceGroupVO group = groupsById.get(source.getId());
            if (group == null) {
                Future<SearchSourceGroupVO> future = futures.get(source.getId());
                if (future != null) {
                    future.cancel(true);
                }
                groups.add(new SearchSourceGroupVO(String.valueOf(source.getId()), source.getName(),
                        "timeout", deadlineMs, "search deadline exceeded", false, List.of()));
                continue;
            }
            List<SearchBookItemVO> items = group.items();
            boolean groupTruncated = group.truncated();
            if (items.size() > capPerSource) {
                items = new ArrayList<>(items.subList(0, capPerSource));
                groupTruncated = true;
            }
            if (remainingCap <= 0) {
                if (!items.isEmpty()) {
                    groupTruncated = true;
                    items = List.of();
                }
            } else if (items.size() > remainingCap) {
                items = new ArrayList<>(items.subList(0, remainingCap));
                groupTruncated = true;
                remainingCap = 0;
            } else {
                remainingCap -= items.size();
            }
            if (groupTruncated) {
                truncatedOverall = true;
            }
            groups.add(new SearchSourceGroupVO(group.sourceId(), group.sourceName(), group.status(),
                    group.durationMs(), group.error(), groupTruncated, items));
        }
        return new SearchResponseVO(groups, truncatedOverall);
    }

    private SearchSourceGroupVO searchSingle(Long ownerId, BookSource source, String keyword) {
        long start = System.currentTimeMillis();
        int cap = Math.max(1, properties.getSearchMaxPerSource());
        try {
            List<SourceData.SearchItem> items = sourceEngine.search(ownerId, source, keyword, 1, false);
            boolean truncated = items.size() > cap;
            List<SearchBookItemVO> vos = new ArrayList<>();
            for (int i = 0; i < Math.min(items.size(), cap); i++) {
                SourceData.SearchItem item = items.get(i);
                vos.add(new SearchBookItemVO(String.valueOf(source.getId()), source.getName(),
                        item.bookName(), item.author(), item.kind(), item.wordCount(),
                        item.lastChapter(), item.intro(), item.coverUrl(), item.bookUrl()));
            }
            return new SearchSourceGroupVO(String.valueOf(source.getId()), source.getName(), "success",
                    System.currentTimeMillis() - start, null, truncated, vos);
        } catch (BusinessException e) {
            String status = e.getCode() != null
                    && e.getCode() == ReaderErrorCode.SOURCE_REQUEST_TIMEOUT.getCode() ? "timeout" : "failed";
            return new SearchSourceGroupVO(String.valueOf(source.getId()), source.getName(), status,
                    System.currentTimeMillis() - start,
                    SourceLogSanitizer.sanitizeMessage(e.getMessage()), false, List.of());
        } catch (Throwable e) {
            return new SearchSourceGroupVO(String.valueOf(source.getId()), source.getName(), "failed",
                    System.currentTimeMillis() - start, "search failed", false, List.of());
        }
    }
}
