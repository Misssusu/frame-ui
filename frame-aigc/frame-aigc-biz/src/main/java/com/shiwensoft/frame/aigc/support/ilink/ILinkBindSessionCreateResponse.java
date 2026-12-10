package com.shiwensoft.frame.aigc.support.ilink;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * iLink 绑定会话创建结果。
 *
 * @author frame
 * @date 2026/06/16
 */
@Data
public class ILinkBindSessionCreateResponse {

    private boolean enabled;

    private boolean loggedIn;

    private boolean ready;

    private String botId;

    private String statusMessage;

    private String qrCodeContent;

    private String code;

    private String scene;

    private String botLoginStatus;

    private String bindStatus;

    private String ilinkUserId;

    private Long userId;

    private String username;

    private Long datasetId;

    private String bindText;

    private String bindQrContent;

    private long expiresIn;

    private LocalDateTime expireTime;

    private String message;

}
