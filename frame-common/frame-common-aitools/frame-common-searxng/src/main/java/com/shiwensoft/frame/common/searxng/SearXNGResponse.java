/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * Adapted for PIGX: package name and project conventions changed.
 */

package com.shiwensoft.frame.common.searxng;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.util.List;

/**
 * SearXNG 搜索响应。
 */
@Data
@JsonNaming(SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
class SearXNGResponse {

	private String query;

	private long numberOfResults;

	private List<SearXNGResult> results;

	private List<Answer> answers;

	private List<String> corrections;

	private List<String> suggestions;

	private List<List<String>> unresponsiveEngines;

	/**
	 * SearXNG 直接回答。
	 */
	@Data
	@JsonNaming(SnakeCaseStrategy.class)
	@JsonIgnoreProperties(ignoreUnknown = true)
	static class Answer {

		private String url;

		private String template;

		private String engine;

		private List<String> parsedUrl;

		private String answer;

	}

}
