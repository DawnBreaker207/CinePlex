package com.dawn.common.infra.security;

import com.dawn.common.infra.security.handler.AuthEntryPointJwt;
import com.dawn.common.infra.security.handler.RoleAccessHandler;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.*;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.LogoutFilter;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

@Configuration
@EnableMethodSecurity(securedEnabled = true, jsr250Enabled = true)
@RequiredArgsConstructor
public class SecurityConfig {

    private final AuthEntryPointJwt unauthorizedHandler;

    private final RoleAccessHandler roleAccessHandler;

    private final CorsConfig corsConfig;

    private final SecurityPolicy securityPolicy;

    private final ObjectProvider<LogoutHandler> logoutHandlerProvider;

    private final AuthTokenFilter authTokenFilter;

    @Bean
    @ConditionalOnBean(UserDetailsService.class)
    public AuthenticationManager authenticationManager(
            HttpSecurity http,
            PasswordEncoder passwordEncoder,
            UserDetailsService userDetailsService) throws Exception {
        var authBuilder = http.getSharedObject(AuthenticationManagerBuilder.class);
        authBuilder.userDetailsService(userDetailsService).passwordEncoder(passwordEncoder);
        return authBuilder.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfig.config()))
                .csrf(CsrfConfigurer::disable)
                .headers(this::configHeaders)
                .exceptionHandling(this::configExceptionHandling)
                .sessionManagement(this::configSession)
                .logout(this::configLogout);

        if (securityPolicy.isEnabled()) {
            http.authorizeHttpRequests(this::configAuth);
            // Run before LogoutFilter so SignOutHandler sees SecurityContext and revokes refresh tokens.
            http.addFilterBefore(authTokenFilter, LogoutFilter.class);
        } else {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        }

        return http.build();
    }

    private void configExceptionHandling(ExceptionHandlingConfigurer<HttpSecurity> config) {
        config
                .authenticationEntryPoint(unauthorizedHandler)
                .accessDeniedHandler(roleAccessHandler);
    }

    private void configSession(SessionManagementConfigurer<HttpSecurity> config) {
        config
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS);
    }

    private void configHeaders(HeadersConfigurer<HttpSecurity> headers) {
        headers
                .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                .contentTypeOptions(options -> {})
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .httpStrictTransportSecurity(hsts -> hsts
                        .includeSubDomains(true)
                        .maxAgeInSeconds(31_536_000))
                .addHeaderWriter(new StaticHeadersWriter(
                        "Permissions-Policy",
                        "camera=(), microphone=(), geolocation=(), payment=(self)"));
    }

    private void configAuth(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry config) {
        config
                .requestMatchers("/api/v1/auth/mfa/setup", "/api/v1/auth/mfa/enable", "/api/v1/auth/mfa/disable", "/api/v1/auth/mfa/backup-codes/**", "/api/v1/auth/sessions/**", "/api/v1/auth/password").authenticated()
                .requestMatchers("/api/v1/auth/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/.well-known/jwks.json", "/api/v1/.well-known/jwks.json").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/notification/subscribe/showtime/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/payment/callback/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/payment/callback/vietqr").permitAll()
                .requestMatchers("/ws/**").permitAll()
                .requestMatchers("/api/v1/report/**", "/api/v1/dashboard/**").hasAnyRole("MANAGER", "ADMIN", "OWNER")
                .requestMatchers("/actuator/health", "/actuator/info", "/actuator/prometheus").permitAll()
                .requestMatchers("/api-docs/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/movie/tmdb/**").authenticated()
                .requestMatchers(HttpMethod.GET,
                        "/api/v1/movie/**",
                        "/api/v1/movies/*/reviews",
                        "/api/v1/article/**",
                        "/api/v1/theater/**",
                        "/api/v1/showtime/**",
                        "/api/v1/seats/**",
                        "/api/v1/ai/recommendations",
                        "/api/v1/voucher",
                        "/api/v1/voucher/calculate",
                        "/api/v1/combos",
                        "/api/v1/campaigns",
                        "/api/v1/pricing",
                        "/api/v1/pricing/matrix",
                        "/api/v1/pricing/quote",
                        "/api/v1/rooms/**").permitAll()
                .anyRequest().authenticated();
    }

    private void configLogout(LogoutConfigurer<HttpSecurity> config) {
        LogoutHandler handler = logoutHandlerProvider.getIfAvailable();
        if (handler != null) {
            config.addLogoutHandler(handler);
        }
        config.logoutUrl("/api/v1/auth/logout")
                .logoutSuccessHandler(
                        (req, res, auth) ->
                                res.setStatus(HttpServletResponse.SC_NO_CONTENT)
                );
    }
}
