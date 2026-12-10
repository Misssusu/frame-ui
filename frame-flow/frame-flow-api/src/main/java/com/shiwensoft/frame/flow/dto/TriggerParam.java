package com.shiwensoft.frame.flow.dto;

import lombok.Data;

/**
 * 触发器请求参数
 *
 * @author frame
 */
@Data
public class TriggerParam {

    private String key;

    private Boolean useForm;

    private String formFieldId;

    private String formFieldName;

    private String value;

}
