package com.shiwensoft.frame.common.milvus;

import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.comparison.IsEqualTo;
import dev.langchain4j.store.embedding.filter.comparison.IsIn;
import dev.langchain4j.store.embedding.filter.logical.And;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MilvusMetadataFilterMapperTests {

	@Test
	void shouldMapStringDocumentIdsToInAndKeepExistingConditions() {
		String expression = MilvusMetadataFilterMapper.map(documentVisibilityFilter(), "metadata");

		assertThat(expression)
				.contains("metadata[\"datasetId\"] == \"dataset-1\"")
				.contains("metadata[\"type\"] == \"QUESTION\"")
				.contains("metadata[\"documentId\"] in [")
				.contains("\"doc-100\"", "\"doc-200\"")
				.contains(" and ")
				.doesNotContain(" or ");
	}

	private Filter documentVisibilityFilter() {
		return new And(
				new And(new IsEqualTo("datasetId", "dataset-1"), new IsEqualTo("type", "QUESTION")),
				new IsIn("documentId", List.of("doc-100", "doc-200")));
	}

}
