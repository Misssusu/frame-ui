package com.shiwensoft.frame.auth.support.filter;

import com.shiwensoft.frame.auth.support.core.AuthCaptchaSupport;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class FormLoginValidateCodeFilterTests {

    private final AuthCaptchaSupport captchaSupport = mock(AuthCaptchaSupport.class);

    private final FormLoginValidateCodeFilter filter = new FormLoginValidateCodeFilter(captchaSupport);

    private final FilterChain chain = mock(FilterChain.class);

    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/oauth2/form");

    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void cleanup() {
        RequestContextHolder.resetRequestAttributes();
    }

    static Stream<Arguments> invalidGrants() {
        return Stream.of(null, new String[] { "" }, new String[] { "app" }, new String[] { "mobile" },
                new String[] { "client_credentials" }, new String[] { "authorization_code" },
                new String[] { "refresh_token" }, new String[] { "password", "app" },
                new String[] { "app", "password" }, new String[] { "password", "password" }).map(values -> Arguments.of((Object) values));
    }

    @ParameterizedTest
    @MethodSource("invalidGrants")
    void rejectsInvalidGrantsBeforeCaptchaOrAuthentication(String[] grantTypes) throws Exception {
        if (grantTypes != null) {
            request.setParameter("grant_type", grantTypes);
        }
        applyFilter();
        assertThat(response.getStatus()).isEqualTo(302);
        assertThat(response.getRedirectedUrl()).contains("/token/login?error=");
        verifyNoInteractions(captchaSupport, chain);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void allowsPasswordWithExistingTenantCaptchaPolicy(boolean captchaEnabled) throws Exception {
        request.setParameter("grant_type", "password");
        when(captchaSupport.resolveAuthorizationClientId(request, response, true)).thenReturn("client");
        when(captchaSupport.resolveAuthorizationTenantId(request, response, true)).thenReturn("2");
        when(captchaSupport.isCaptchaEnabled("2", "client")).thenReturn(captchaEnabled);
        applyFilter();
        verify(captchaSupport).isCaptchaEnabled("2", "client");
        verify(captchaSupport, times(captchaEnabled ? 1 : 0)).validateCode(request);
        verify(chain).doFilter(request, response);
    }

    private void applyFilter() throws Exception {
        request.setServletPath("/oauth2/form");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response));
        filter.doFilter(request, response, chain);
    }

}
