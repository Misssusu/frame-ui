package com.shiwensoft.frame.aigc.vo;

import java.util.Map;

/** ONLYOFFICE 浏览器编辑器启动参数。 */
public record AipptOnlyOfficeEditorConfigVO(String documentServerUrl, Map<String, Object> config) { }
