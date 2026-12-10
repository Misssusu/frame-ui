package com.shiwensoft.frame.aigc.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/** ONLYOFFICE DocumentServer 回调。 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AipptOnlyOfficeCallbackDTO {
	private Integer status;
	private String key;
	private String url;
	private Integer error;
	@JsonProperty("forcesavetype")
	private Integer forceSaveType;
}
