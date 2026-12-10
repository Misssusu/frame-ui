package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

import java.util.List;

/**
 * 生成 Skills Markdown 请求 DTO
 * <p>
 * 前端已完成 CURL 生成和参数展平，后端只做描述合并和模板渲染
 *
 * @author frame
 * @date 2026-03-23
 */
@Data
public class AiGenerateSkillsDTO {

    /**
     * 选中的接口列表
     */
    private List<EndpointInfo> endpoints;

    /**
     * 单个接口信息（前端已预处理）
     *
     * @author frame
     * @date 2026-03-23
     */
    @Data
    public static class EndpointInfo {

        /**
         * HTTP 方法，如 GET/POST/PUT/DELETE
         */
        private String method;

        /**
         * 接口路径，如 /admin/user/page
         */
        private String path;

        /**
         * 接口描述（Swagger summary 或用户编辑后的描述）
         */
        private String summary;

        /**
         * 前端已生成的 CURL 预览命令
         */
        private String curl;

        /**
         * 前端已展平的参数列表
         */
        private List<ParamInfo> params;

    }

    /**
     * 参数信息（前端已展平）
     *
     * @author frame
     * @date 2026-03-23
     */
    @Data
    public static class ParamInfo {

        /**
         * 参数键，如 "query.current" 或 "body.user.name"
         */
        private String key;

        /**
         * 参数名
         */
        private String name;

        /**
         * 数据类型
         */
        private String type;

        /**
         * 是否必填
         */
        private boolean required;

        /**
         * 参数描述
         */
        private String description;

    }

}
