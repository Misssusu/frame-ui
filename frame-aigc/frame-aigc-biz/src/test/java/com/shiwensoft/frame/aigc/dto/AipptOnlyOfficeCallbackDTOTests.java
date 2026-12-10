package com.shiwensoft.frame.aigc.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AipptOnlyOfficeCallbackDTOTests {

	@Test
	void readsOnlyOfficeForceSaveType() throws Exception {
		AipptOnlyOfficeCallbackDTO callback = new ObjectMapper()
			.readValue("{\"status\":6,\"forcesavetype\":0}", AipptOnlyOfficeCallbackDTO.class);

		assertThat(callback.getForceSaveType()).isZero();
	}

}
