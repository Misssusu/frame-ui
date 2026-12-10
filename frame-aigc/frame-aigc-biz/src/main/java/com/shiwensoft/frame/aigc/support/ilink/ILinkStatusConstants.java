package com.shiwensoft.frame.aigc.support.ilink;

/**
 * iLink 状态常量。
 *
 * @author frame
 * @date 2026/06/16
 */
public final class ILinkStatusConstants {

    // Bot 登录态（bot_login_status 字段）：iLink Bot 自身的扫码登录状态
    public static final String BOT_WAIT_SCAN = "WAIT_SCAN";

    public static final String BOT_LOGGED_IN = "LOGGED_IN";

    public static final String BOT_EXPIRED = "EXPIRED";

    // 用户绑定态（bind_status 字段）：微信用户与 PIGX 账号的绑定流程状态
    public static final String BIND_WAIT_SCAN = "WAIT_SCAN";

    public static final String BIND_WAIT_MESSAGE = "WAIT_MESSAGE";

    public static final String BIND_BOUND = "BOUND";

    public static final String BIND_EXPIRED = "EXPIRED";

    public static final String BIND_DISABLED = "DISABLED";

    // 前端展示态：聚合 Bot 登录态与绑定态后返回给前端的简化状态
    public static final String FRONT_PENDING = "PENDING";

    public static final String FRONT_BOUND = "BOUND";

    public static final String FRONT_EXPIRED = "EXPIRED";

    private ILinkStatusConstants() {
    }

}
