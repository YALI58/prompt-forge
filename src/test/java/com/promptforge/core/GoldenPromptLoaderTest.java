/*
 * 语言: Java 17 · 文件: GoldenPromptLoaderTest.java · 靶: 金标集加载容错
 */
package com.promptforge.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GoldenPromptLoaderTest {

    private final GoldenPromptLoader loader = new GoldenPromptLoader();

    @TempDir
    Path tmp;

    @Test
    void loads_cases_with_defaults() throws Exception {
        Path file = tmp.resolve("golden.jsonl");
        Files.writeString(file, """
                # 注释
                {"id":"c1","prompt":"写个爬虫"}
                {"id":"q1","prompt":"方案可行吗","expectScenario":"qa"}
                """);
        List<GoldenPromptLoader.GoldenPrompt> cases = loader.load(file.toString());
        assertEquals(2, cases.size());
        assertEquals("qa", cases.get(0).expectScenario()); // 缺省兜底 qa
        assertEquals("q1", cases.get(1).id());
    }

    @Test
    void skips_bad_lines_without_killing_batch() throws Exception {
        Path file = tmp.resolve("broken.jsonl");
        Files.writeString(file, """
                {"id":"ok","prompt":"有效"}
                坏行不是JSON
                {"id":"empty"}
                """);
        List<GoldenPromptLoader.GoldenPrompt> cases = loader.load(file.toString());
        assertEquals(1, cases.size());
    }

    @Test
    void missing_file_fails_fast() {
        assertThrows(IllegalArgumentException.class, () -> loader.load(tmp.resolve("nope.jsonl").toString()));
    }

    @Test
    void all_invalid_fails_fast() throws Exception {
        Path file = tmp.resolve("all-bad.jsonl");
        Files.writeString(file, "# 只有注释\n");
        assertThrows(IllegalArgumentException.class, () -> loader.load(file.toString()));
    }
}
