/*
 * 语言: Java 17 · 文件: GoldenPromptLoader.java · 靶: 金标 prompt 集 JSONL 加载
 * 容错策略与 ragent 金标集加载器同款：注释/空行跳过、坏行告警不废整场
 */
package com.promptforge.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class GoldenPromptLoader {

    public record GoldenPrompt(String id, String prompt, String expectScenario) {
    }

    public List<GoldenPrompt> load(String path) {
        File file = new File(path);
        if (!file.exists()) {
            throw new IllegalArgumentException("金标集文件不存在: " + path);
        }
        List<GoldenPrompt> cases = new ArrayList<>();
        List<String> lines;
        try {
            lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalArgumentException("金标集读取失败: " + e.getMessage());
        }
        ObjectMapper mapper = new ObjectMapper();
        int lineNo = 0;
        for (String line : lines) {
            lineNo++;
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            try {
                var node = mapper.readTree(trimmed);
                String prompt = node.path("prompt").asText("");
                if (prompt.isBlank()) {
                    log.warn("金标集第 {} 行缺 prompt，跳过", lineNo);
                    continue;
                }
                cases.add(new GoldenPrompt(
                        node.path("id").asText("case-" + lineNo),
                        prompt,
                        node.path("expectScenario").asText("qa")));
            } catch (Exception e) {
                log.warn("金标集第 {} 行解析失败，跳过: {}", lineNo, e.getMessage());
            }
        }
        if (cases.isEmpty()) {
            throw new IllegalArgumentException("金标集无有效用例: " + path);
        }
        return cases;
    }
}
