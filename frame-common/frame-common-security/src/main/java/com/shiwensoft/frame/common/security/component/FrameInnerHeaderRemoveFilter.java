package com.shiwensoft.frame.common.security.component;

import cn.hutool.core.net.Ipv4Util;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.common.core.constant.SecurityConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.tomcat.util.net.IPv6Utils;
import org.jetbrains.annotations.NotNull;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 避免前端请求伪造 inner header 直接进行服务调用，但又没有按要求配置nginx 过滤
 * <p>
 * 仅针对单体架构下生效，微服务架构下网关已经做了过滤
 *
 * @author frame
 * @date 2025/09/26
 */
@Slf4j
@ConditionalOnProperty(value = "security.micro", havingValue = "false")
public class FrameInnerHeaderRemoveFilter extends OncePerRequestFilter {

    /**
     * 执行过滤器内部处理逻辑
     *
     * @param request     HTTP请求对象
     * @param response    HTTP响应对象
     * @param filterChain 过滤器链
     * @throws ServletException 如果发生servlet相关异常
     * @throws IOException      如果发生I/O异常
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, @NotNull HttpServletResponse response, @NotNull FilterChain filterChain) throws ServletException, IOException {
        // 使用容器提供的连接地址，不从调用者可填写的转发头提取 IP。
        String clientIP = request.getRemoteAddr();

        // 兼容 IPv4 回环不解析主机名。
        if (StrUtil.equalsAny(clientIP, Ipv4Util.LOCAL_IP)) {
            filterChain.doFilter(request, response);
            return;
        }

        String fromHeader = request.getHeader(SecurityConstants.FROM);
        // 普通请求不携带内部标记，交给后续认证与权限检查。
        if (StrUtil.isBlank(fromHeader)) {
            filterChain.doFilter(request, response);
            return;
        }

        // 外部连接或经过代理的请求，不允许自行声明为内部调用。
        log.warn("请求 IP {}，疑似进行系统注入操作，请注意", clientIP);
        response.setStatus(HttpStatus.FORBIDDEN.value());
    }
}
