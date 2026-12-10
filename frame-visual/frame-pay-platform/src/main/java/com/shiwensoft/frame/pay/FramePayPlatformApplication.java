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

package com.shiwensoft.frame.pay;

import com.shiwensoft.frame.common.feign.annotation.EnableFrameFeignClients;
import com.shiwensoft.frame.common.security.annotation.EnableFrameResourceServer;
import com.shiwensoft.frame.common.swagger.annotation.EnableOpenApi;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * @author frame
 * @date 2019年05月27日17:25:38
 * <p>
 * 支付模块
 */
@EnableOpenApi("pay")
@EnableFrameFeignClients
@EnableDiscoveryClient
@EnableFrameResourceServer
@SpringBootApplication
public class FramePayPlatformApplication {

	public static void main(String[] args) {
		SpringApplication.run(FramePayPlatformApplication.class, args);
	}

}
