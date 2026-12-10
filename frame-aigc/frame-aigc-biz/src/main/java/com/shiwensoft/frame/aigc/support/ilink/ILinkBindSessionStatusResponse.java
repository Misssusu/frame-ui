package com.shiwensoft.frame.aigc.support.ilink;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * iLink 绑定会话状态。
 *
 * @author frame
 * @date 2026/06/16
 */
@Data
public class ILinkBindSessionStatusResponse implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private String code;

    private String scene;

    private String botLoginStatus;

    private String bindStatus;

    private String status;

    private boolean bound;

    private boolean waitingMessage;

    private String ilinkUserId;

    private String botId;

    private Long tenantId;

    private Long userId;

    private String username;

    private Long datasetId;

    private LocalDateTime expireTime;

    private String message;

}
