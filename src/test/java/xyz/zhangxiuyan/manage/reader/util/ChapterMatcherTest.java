package xyz.zhangxiuyan.manage.reader.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChapterMatcherTest {

    @Test
    @DisplayName("标题归一化去除空白/标点，全角转半角")
    void normalizesTitle() {
        assertThat(ChapterMatcher.normalizeTitle("  第１２章：风起（上） ")).isEqualTo("第12章风起上");
    }

    @Test
    @DisplayName("标题打分：完全一致 1.0，包含 0.75，章节号相同 0.8")
    void titleScores() {
        assertThat(ChapterMatcher.titleScore("第一章 风起", "第一章  风起")).isEqualTo(1.0);
        assertThat(ChapterMatcher.titleScore("第一章 风起", "风起")).isEqualTo(0.75);
        assertThat(ChapterMatcher.titleScore("第12章 风起", "第十二章 云涌")).isEqualTo(0.8);
        assertThat(ChapterMatcher.titleScore("完全无关的标题", "另一个无关标题")).isLessThan(0.7);
    }

    @Test
    @DisplayName("章节号解析支持阿拉伯数字与中文数字")
    void extractsChapterNumber() {
        assertThat(ChapterMatcher.extractChapterNumber("第12章 风起")).isEqualTo(12);
        assertThat(ChapterMatcher.extractChapterNumber("第一百二十三章 云涌")).isEqualTo(123);
        assertThat(ChapterMatcher.extractChapterNumber("序章")).isNull();
    }

    @Test
    @DisplayName("序号距离得分与正文指纹得分")
    void orderAndFingerprintScores() {
        assertThat(ChapterMatcher.orderScore(100, 101)).isGreaterThan(0.95);
        assertThat(ChapterMatcher.orderScore(100, 10)).isLessThan(0.2);
        assertThat(ChapterMatcher.orderScore(-1, 5)).isEqualTo(0.5);

        String fpA = ChapterMatcher.normalizeContentPrefix("<p>天地玄黄，宇宙洪荒。</p>", 100);
        String fpB = ChapterMatcher.normalizeContentPrefix("天地玄黄 宇宙洪荒！", 100);
        assertThat(ChapterMatcher.fingerprintScore(fpA, fpB)).isEqualTo(1.0);
        assertThat(ChapterMatcher.fingerprintScore("abcde", "vwxyz")).isZero();
        assertThat(ChapterMatcher.fingerprintScore("", "abc")).isZero();
    }

    @Test
    @DisplayName("综合得分：无指纹时按 0.75/0.25 归一化；有指纹时 0.6/0.2/0.2")
    void combinedScores() {
        assertThat(ChapterMatcher.combinedScore(1.0, 1.0, null)).isEqualTo(1.0);
        assertThat(ChapterMatcher.combinedScore(0.0, 0.0, null)).isZero();
        assertThat(ChapterMatcher.combinedScore(1.0, 1.0, 1.0)).isEqualTo(1.0);
        assertThat(ChapterMatcher.combinedScore(0.0, 0.0, 1.0)).isCloseTo(0.2, org.assertj.core.data.Offset.offset(0.0001));
    }
}
