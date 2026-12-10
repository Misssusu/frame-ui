package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * {@link AiTaskServiceImpl} 测试
 *
 * @author frame
 * @date 2026/06/20
 */
class AiTaskServiceImplTests {

	@Test
	void collectKnowhereReferencedFilePathsUsesMetadataFilePathReferencedByAnyContent() {
		String chunksJson = """
				{"chunks":[{"type":"text","content":"正文\\n[tables/table-0 企业税务信息表.html]\\n[images/image-1-Company Seal.jpg]","metadata":{"summary":"ignored"}},{"type":"table","content":"<table><tr><td>纳税人名称</td></tr></table>","metadata":{"file_path":"tables/table-0 企业税务信息表.html"}},{"type":"image","content":"盖章\\n[image-1-Company Seal.jpg]","metadata":{"file_path":"images/image-1-Company Seal.jpg"}},{"type":"image","content":"未引用资源","metadata":{"file_path":"images/unreferenced.jpg"}}]}
				""";

		JSONArray chunks = JSONUtil.parseObj(chunksJson).getJSONArray("chunks");
		List<String> filePathList = AiTaskServiceImpl.collectKnowhereReferencedFilePaths(chunks);

		assertEquals(List.of("tables/table-0 企业税务信息表.html", "images/image-1-Company Seal.jpg"), filePathList);
	}

	@Test
	void buildKnowhereContentListReturnsOnlyContentAndReplacesReferences() {
		String chunksJson = """
				{"chunks":[{"type":"text","content":"正文\\n[tables/table-0 企业税务信息表.html]\\n[images/image-1-Company Seal.jpg]","path":"ignored","metadata":{"summary":"ignored"}},{"type":"table","content":"<table><tr><td>纳税人名称</td></tr></table>","path":"ignored","metadata":{"file_path":"tables/table-0 企业税务信息表.html"}},{"type":"image","content":"盖章\\n[image-1-Company Seal.jpg]","path":"ignored","metadata":{"file_path":"images/image-1-Company Seal.jpg"}}]}
				""";
		String imageUrl = "/api/admin/sys-file/oss/file?fileName=image-1-Company Seal.jpg";
		String tableUrl = "/api/admin/sys-file/oss/file?fileName=table-0 企业税务信息表.html";

		List<String> contentList = AiTaskServiceImpl.buildKnowhereContentList(chunksJson,
				Map.of("tables/table-0 企业税务信息表.html", tableUrl, "images/image-1-Company Seal.jpg", imageUrl,
						"image-1-Company Seal.jpg", imageUrl));

		assertEquals(3, contentList.size());
		assertEquals("正文\n![](" + tableUrl + ")\n![](" + imageUrl + ")", contentList.get(0));
		assertEquals("<table><tr><td>纳税人名称</td></tr></table>", contentList.get(1));
		assertEquals("盖章\n![](" + imageUrl + ")", contentList.get(2));
		assertFalse(contentList.toString().contains("file_path"));
		assertFalse(contentList.toString().contains("ignored"));
	}

	@Test
	void buildKnowhereContentListReturnsChunkContentOnly() {
		String chunksJson = """
				{"chunks":[{"type":"text","content":"协议书号：91370702MAc8DA2A96","path":"协议.pdf"},{"type":"table","content":"<table><tr><td>纳税人名称</td></tr></table>","path":"tables/table-0.html"},{"type":"image","content":"盖章 <details>0\\n/api/admin/sys-file/oss/file?fileName=image-1-Company Seal.jpg\\n","path":"images/image-1-Company Seal.jpg"}]}
				""";

		List<String> contentList = AiTaskServiceImpl.buildKnowhereContentList(chunksJson);

		assertEquals(3, contentList.size());
		assertEquals("协议书号：91370702MAc8DA2A96", contentList.get(0));
		assertEquals("<table><tr><td>纳税人名称</td></tr></table>", contentList.get(1));
		assertEquals("""
				盖章 <details>0
				/api/admin/sys-file/oss/file?fileName=image-1-Company Seal.jpg
				""".stripTrailing(), contentList.get(2));
	}

}
