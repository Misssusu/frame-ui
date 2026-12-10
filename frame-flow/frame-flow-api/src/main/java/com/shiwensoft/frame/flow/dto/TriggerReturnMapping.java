package com.shiwensoft.frame.flow.dto;

import lombok.Data;

/**
 * 触发器返回值映射
 *
 * @author frame
 */
@Data
public class TriggerReturnMapping {

    private String formFieldId;

    private String formFieldName;

    private String responseKey;

}
