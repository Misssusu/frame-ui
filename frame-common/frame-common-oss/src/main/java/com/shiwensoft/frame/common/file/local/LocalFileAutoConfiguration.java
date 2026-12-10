/*
 *    Copyright (c) 2018-2025, frame All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice,
 * this list of conditions and the following disclaimer.
 * Redistributions in binary form must reproduce the above copyright
 * notice, this list of conditions and the following disclaimer in the
 * documentation and/or other materials provided with the distribution.
 * Neither the name of the pig4cloud.com developer nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 * Author: frame
 */

package com.shiwensoft.frame.common.file.local;

import com.shiwensoft.frame.common.file.core.FileProperties;
import com.shiwensoft.frame.common.file.core.FileTemplate;
import com.shiwensoft.frame.common.file.core.LocalFileTypeCondition;
import lombok.AllArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;

/**
 * aws 自动配置类
 *
 * @author frame
 * @author 858695266
 */
@AllArgsConstructor
public class LocalFileAutoConfiguration {

	private final FileProperties properties;

	@Bean
	@ConditionalOnMissingBean(LocalFileTemplate.class)
    @Conditional(LocalFileTypeCondition.class)
	public FileTemplate localFileTemplate() {
		return new LocalFileTemplate(properties);
	}

}
