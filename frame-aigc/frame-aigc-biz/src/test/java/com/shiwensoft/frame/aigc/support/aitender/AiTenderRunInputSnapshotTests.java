package com.shiwensoft.frame.aigc.support.aitender;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.enums.AiTenderRunTypeEnum;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link AiTenderRunInputSnapshot} 兼容性测试。
 *
 * @author frame
 * @date 2026-08-11
 */
class AiTenderRunInputSnapshotTests {

	@Test
	void missingRoleSnapshotFallsBackToEmptyRoles() throws Exception {
		String json = """
				{
				  "projectId": 1,
				  "runType": "OUTLINE",
				  "sectionId": null,
				  "versions": null,
				  "sourceHash": "hash",
				  "sectionContentVersion": null
				}
				""";

		AiTenderRunInputSnapshot snapshot = new ObjectMapper().readValue(json, AiTenderRunInputSnapshot.class);

		assertThat(snapshot.runType()).isEqualTo(AiTenderRunTypeEnum.OUTLINE);
		assertThat(snapshot.roleIds()).isEmpty();
	}

}
