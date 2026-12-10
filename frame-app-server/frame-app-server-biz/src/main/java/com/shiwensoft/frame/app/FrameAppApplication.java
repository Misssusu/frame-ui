package com.shiwensoft.frame.app;

import com.shiwensoft.frame.common.feign.annotation.EnableFrameFeignClients;
import com.shiwensoft.frame.common.security.annotation.EnableFrameResourceServer;
import com.shiwensoft.frame.common.swagger.annotation.EnableOpenApi;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * @author frame archetype
 * <p>
 * 项目启动类
 */
@EnableOpenApi("app")
@EnableFrameFeignClients
@EnableDiscoveryClient
@EnableFrameResourceServer
@SpringBootApplication
public class FrameAppApplication {

	public static void main(String[] args) {
		SpringApplication.run(FrameAppApplication.class, args);
	}

}
