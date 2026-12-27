package xyz.zhangxiuyan.manage.reader.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.entity.LibraryBook;
import xyz.zhangxiuyan.manage.reader.entity.ReadingProgress;
import xyz.zhangxiuyan.manage.reader.entity.dto.ProgressSaveDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ProgressSaveVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.mapper.ReadingProgressMapper;
import xyz.zhangxiuyan.manage.reader.service.LibraryBookService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReadingProgressServiceImplTest {

    @Mock
    private ReadingProgressMapper progressMapper;

    @Mock
    private LibraryBookService libraryBookService;

    private ReadingProgressServiceImpl service;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        service = new ReadingProgressServiceImpl(progressMapper, libraryBookService, mapper);
        when(libraryBookService.requireOwnedBook(1L, 9L)).thenReturn(new LibraryBook());
    }

    private ProgressSaveDTO pdfDto(int version) throws Exception {
        return new ProgressSaveDTO("pdf", mapper.readTree("{\"page\":5,\"scrollOffset\":0.5}"), 50.0, version);
    }

    private ReadingProgress existing(int version) {
        ReadingProgress p = new ReadingProgress();
        p.setId(100L);
        p.setUserId(9L);
        p.setBookId(1L);
        p.setLocationType("pdf");
        p.setLocationJson("{\"page\":1,\"scrollOffset\":0.0}");
        p.setPercentage(10.0);
        p.setVersion(version);
        p.setDeleted(0);
        return p;
    }

    @Test
    @DisplayName("首次保存创建 version=1 的记录并返回 accepted=true")
    void firstSaveCreatesVersionOne() throws Exception {
        when(progressMapper.selectOne(any())).thenReturn(null);

        ProgressSaveVO result = service.save(1L, 9L, pdfDto(0));

        assertThat(result.accepted()).isTrue();
        assertThat(result.progress().version()).isEqualTo(1);
        assertThat(result.progress().location().get("page").asInt()).isEqualTo(5);
        ArgumentCaptor<ReadingProgress> captor = ArgumentCaptor.forClass(ReadingProgress.class);
        verify(progressMapper).insert(captor.capture());
        assertThat(captor.getValue().getVersion()).isEqualTo(1);
        assertThat(captor.getValue().getLocationType()).isEqualTo("pdf");
    }

    @Test
    @DisplayName("无记录但携带非零版本视为冲突，不写入")
    void firstSaveWithNonZeroVersionConflicts() throws Exception {
        when(progressMapper.selectOne(any())).thenReturn(null);

        ProgressSaveVO result = service.save(1L, 9L, pdfDto(3));

        assertThat(result.accepted()).isFalse();
        assertThat(result.progress()).isNull();
        verify(progressMapper, never()).insert(any(ReadingProgress.class));
    }

    @Test
    @DisplayName("版本匹配时更新并递增版本")
    void matchingVersionUpdates() throws Exception {
        when(progressMapper.selectOne(any())).thenReturn(existing(3));
        when(progressMapper.update(any(), any())).thenReturn(1);

        ProgressSaveVO result = service.save(1L, 9L, pdfDto(3));

        assertThat(result.accepted()).isTrue();
        assertThat(result.progress().version()).isEqualTo(4);
        verify(progressMapper).update(any(), any());
    }

    @Test
    @DisplayName("过期版本返回 accepted=false 与服务端当前进度，不更新")
    void staleVersionConflicts() throws Exception {
        when(progressMapper.selectOne(any())).thenReturn(existing(3));

        ProgressSaveVO result = service.save(1L, 9L, pdfDto(2));

        assertThat(result.accepted()).isFalse();
        assertThat(result.progress().version()).isEqualTo(3);
        assertThat(result.progress().location().get("page").asInt()).isEqualTo(1);
        verify(progressMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("并发写入导致条件更新影响 0 行时返回最新服务端进度")
    void concurrentWriteConflicts() throws Exception {
        ReadingProgress latest = existing(4);
        latest.setLocationJson("{\"page\":9,\"scrollOffset\":1.0}");
        when(progressMapper.selectOne(any())).thenReturn(existing(3), latest);
        when(progressMapper.update(any(), any())).thenReturn(0);

        ProgressSaveVO result = service.save(1L, 9L, pdfDto(3));

        assertThat(result.accepted()).isFalse();
        assertThat(result.progress().version()).isEqualTo(4);
        assertThat(result.progress().location().get("page").asInt()).isEqualTo(9);
    }

    @Test
    @DisplayName("不支持的位置类型被拒绝")
    void rejectsUnsupportedLocationType() throws Exception {
        ProgressSaveDTO dto = new ProgressSaveDTO("audio", mapper.readTree("{}"), 1.0, 0);

        assertThatThrownBy(() -> service.save(1L, 9L, dto))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.PROGRESS_INVALID.getCode()));
    }

    @Test
    @DisplayName("百分比被裁剪到 0..100")
    void clampsPercentage() throws Exception {
        when(progressMapper.selectOne(any())).thenReturn(null);
        ProgressSaveDTO dto = new ProgressSaveDTO("pdf",
                mapper.readTree("{\"page\":0,\"scrollOffset\":0}"), 150.0, 0);

        ProgressSaveVO result = service.save(1L, 9L, dto);

        assertThat(result.progress().percentage()).isEqualTo(100.0);
    }
}
