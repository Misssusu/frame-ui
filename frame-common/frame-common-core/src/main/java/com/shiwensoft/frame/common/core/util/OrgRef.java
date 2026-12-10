package com.shiwensoft.frame.common.core.util;

import java.io.Serializable;

/**
 * 组织选择器存储项：用户、部门、角色、岗位的 ID 与选择时的名称快照。
 * <p>
 * 业务字段以 JSON 数组 {@code [{"id":"1","name":"张三"}]} 存储，配合 JacksonTypeHandler 使用。
 *
 * @param id 组织对象 ID，字符串避免前端大数精度丢失
 * @param name 选择时的名称快照，改名后不同步
 */
public record OrgRef(String id, String name) implements Serializable {

}
