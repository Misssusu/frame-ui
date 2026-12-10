package com.shiwensoft.frame.report;

import com.shiwensoft.frame.common.feign.annotation.EnableFrameFeignClients;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 业务模板
 *
 * @author lr
 * @since 2023-04-05
 */
@EnableFrameFeignClients
@SpringBootApplication
public class FrameReportPlatformApplication {

	public static void main(String[] args) {
		SpringApplication.run(FrameReportPlatformApplication.class);
	}

}
