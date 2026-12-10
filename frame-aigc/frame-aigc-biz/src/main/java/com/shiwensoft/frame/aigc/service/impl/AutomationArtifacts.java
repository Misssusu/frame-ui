package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.common.file.core.FileProperties;
import com.shiwensoft.frame.common.file.core.FileTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
class AutomationArtifacts {

	private final FileTemplate storage;
	private final FileProperties properties;

	// 与默认公共文件桶隔离，文件名仅用于展示。
	private String bucket() {
		return properties.getBucketName() + "-automation";
	}

	private String key(long tenant, String run, String file) {
		return tenant + "/" + run + "/" + file;
	}

	void write(long tenant, String run, String file, byte[] bytes) {
		try {
			storage.createBucket(bucket());
			storage.putObject(bucket(), key(tenant, run, file), new ByteArrayInputStream(bytes));
		}
		catch (Exception error) {
			throw new IllegalStateException("自动化产物保存失败", error);
		}
	}

	byte[] read(long tenant, String run, String file) {
		try (var object = storage.getObject(bucket(), key(tenant, run, file))) {
			return object.getObjectContent().readAllBytes();
		}
		catch (Exception error) {
			throw new IllegalStateException("自动化产物读取失败", error);
		}
	}

	void remove(long tenant, String run, String file) {
		try {
			storage.removeObject(bucket(), key(tenant, run, file));
		}
		catch (Exception error) {
			throw new IllegalStateException("自动化产物清理失败", error);
		}
	}

	static List<Map<String, String>> list(String json) {
		if (json == null)
			return List.of();
		return JSONUtil.parseArray(json).toList(cn.hutool.json.JSONObject.class).stream()
			.map(item -> Map.of("id", item.getStr("id"), "name", item.getStr("name")))
			.sorted(Comparator.comparing(entry -> entry.get("name"))).toList();
	}
}
