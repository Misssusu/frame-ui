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

package com.shiwensoft.frame.bi;

import com.shiwensoft.frame.common.feign.annotation.EnableFrameFeignClients;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * @author frame
 * @date 2022-04-06
 * <p>
 */
@EnableFrameFeignClients
@EnableDiscoveryClient
@SpringBootApplication(scanBasePackages = {"org.jeecg.modules.jmreport", "com.shiwensoft.frame.bi"})
public class FrameJimuApplication {

	public static void main(String[] args) {
		SpringApplication.run(FrameJimuApplication.class, args);
	}

}
