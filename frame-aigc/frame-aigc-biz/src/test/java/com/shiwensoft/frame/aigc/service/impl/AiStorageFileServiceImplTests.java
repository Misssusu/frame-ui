package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiStorageFileServiceImplTests {

	@Test
	void buildAiStorageCollectionNameAppendsDimension() {
		AiModelEntity model = new AiModelEntity();
		model.setDimensions(2560);

		String collectionName = AiStorageFileServiceImpl.buildAiStorageCollectionName(model);

		assertThat(collectionName).isEqualTo("AI_STORAGE_FILE_COLLECTION_2560");
	}

}
