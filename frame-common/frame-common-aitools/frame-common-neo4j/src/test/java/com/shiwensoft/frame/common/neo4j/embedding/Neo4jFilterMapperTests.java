package com.shiwensoft.frame.common.neo4j.embedding;

import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.comparison.IsEqualTo;
import dev.langchain4j.store.embedding.filter.comparison.IsIn;
import dev.langchain4j.store.embedding.filter.logical.And;
import org.junit.jupiter.api.Test;
import org.neo4j.cypherdsl.core.Condition;
import org.neo4j.cypherdsl.core.Cypher;
import org.neo4j.cypherdsl.core.Node;
import org.neo4j.cypherdsl.core.Statement;
import org.neo4j.cypherdsl.core.renderer.Renderer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Neo4jFilterMapperTests {

	@Test
	void shouldMapDocumentIdsToScalarInAndKeepExistingConditions() {
		Node node = Cypher.node("Embedding").named("embedding");
		Filter filter = documentVisibilityFilter();
		Condition condition = new Neo4jFilterMapper(node).getCondition(filter);
		Statement statement = Cypher.match(node).where(condition).returning(node).build();

		String cypher = Renderer.getDefaultRenderer().render(statement);

		assertThat(cypher).contains("datasetId", "type", "documentId", "doc-100", "doc-200", " AND ", " IN [");
		assertThat(cypher.toLowerCase()).doesNotContain("any(");
	}

	private Filter documentVisibilityFilter() {
		return new And(
				new And(new IsEqualTo("datasetId", "dataset-1"), new IsEqualTo("type", "QUESTION")),
				new IsIn("documentId", List.of("doc-100", "doc-200")));
	}

}
