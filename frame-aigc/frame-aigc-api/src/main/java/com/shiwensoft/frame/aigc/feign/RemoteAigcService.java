/*
 *
 *      Copyright (c) 2018-2025, frame All rights reserved.
 *
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice,
 *  this list of conditions and the following disclaimer.
 *  Redistributions in binary form must reproduce the above copyright
 *  notice, this list of conditions and the following disclaimer in the
 *  documentation and/or other materials provided with the distribution.
 *  Neither the name of the pig4cloud.com developer nor the names of its
 *  contributors may be used to endorse or promote products derived from
 *  this software without specific prior written permission.
 *  Author: frame
 *
 */

package com.shiwensoft.frame.aigc.feign;

import com.shiwensoft.frame.common.core.constant.ServiceNameConstants;
import org.springframework.cloud.openfeign.FeignClient;

/**
 * AIGC 远程服务调用接口
 * <p>
 * 提供其他微服务模块调用 AIGC 模块功能的 Feign 客户端。
 * 支持知识库检索、AI 对话、文档解析等能力的远程调用。
 *
 * @author frame
 * @date 2026/01/27
 */
@FeignClient(contextId = "remoteAigcService", value = ServiceNameConstants.AIGC_SERVICE)
public interface RemoteAigcService {

}
