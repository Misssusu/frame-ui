package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.dto.Html2DocxReqDto;
import com.shiwensoft.frame.aigc.service.DocumentConversionService;
import com.shiwensoft.frame.common.core.util.R;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/html/convert")
public class HtmlToDocxController {

	private final DocumentConversionService documentConversionService;

    /**
     * 方式一：POST 原始 HTML 字符串（Content-Type: text/plain 或 application/json 里取字段）
     */
    @PostMapping(value = "/html", consumes = {MediaType.TEXT_PLAIN_VALUE, MediaType.APPLICATION_JSON_VALUE})
    public ResponseEntity<byte[]> htmlStringToDocx(@RequestBody Html2DocxReqDto dto) throws Exception {
        if (!StringUtils.hasText(dto.getHtml())) {
            return ResponseEntity.badRequest().body(("html 为空").getBytes(StandardCharsets.UTF_8));
        }
		byte[] docx = documentConversionService.htmlToDocx(dto.getHtml().getBytes(StandardCharsets.UTF_8), dto.getBaseUrl());
        return asAttachment(docx, "converted-" + now() + ".docx");
    }

    /**
     * 方式二：上传 HTML 文件
     */
    @PostMapping(value = "/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<byte[]> htmlFileToDocx(@RequestPart("file") MultipartFile file,
                                                 @RequestParam(required = false) String baseUrl) throws Exception {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(("文件为空").getBytes(StandardCharsets.UTF_8));
        }
		byte[] docx = documentConversionService.htmlToDocx(file.getBytes(), baseUrl);
        return asAttachment(docx, filenameStem(file.getOriginalFilename()) + "-" + now() + ".docx");
    }

    /**
     * 上传 docx 文件并转换成 html 字符串返回
     */
    @PostMapping(value = "/docx/html")
    public R docxFileToHtml(@RequestPart("file") MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            return R.failed("文件为空");
        }
        try (InputStream in = file.getInputStream()) {
			String html = documentConversionService.wordToHtml(in);
            Map<String, String> data = new HashMap<>();
            data.put("content", html);
            data.put("name", file.getOriginalFilename());
            return R.ok(data);
        }
    }

    /**
     * 统一下载响应
     */
    private ResponseEntity<byte[]> asAttachment(byte[] bytes, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(bytes);
    }

    private String filenameStem(String name) {
        if (!StringUtils.hasText(name)) return "converted";
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private String now() {
        return DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now());
    }

}
