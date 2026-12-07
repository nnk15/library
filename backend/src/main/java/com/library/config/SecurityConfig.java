package com.library.config;

import com.library.security.JsonSecurityHandlers;
import com.library.security.LibraryUserDetailsService;
import com.library.security.OriginCheckFilter;
import com.library.security.SessionValidationFilter;
import com.library.user.UserRepository;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

/**
 * Full Spring Security 7 configuration (Slice 02):
 * - Argon2id PasswordEncoder (19 MiB, 2 iterations, parallelism 1)
 * - Session-backed CSRF (X-CSRF-TOKEN) + Origin/Referer validation
 * - Explicit REST Login session rotation (ChangeSessionId + CsrfAuthenticationStrategy)
 * - Live DB status & auth_revision + 7-day absolute timeout enforcement
 * - Strict deny-by-default RBAC (/api/v1/account/** -> READER, /api/v1/admin/** -> ADMIN)
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    public static final String CSRF_HEADER_NAME = "X-CSRF-TOKEN";

    @Bean
    PasswordEncoder passwordEncoder() {
        // Argon2id: salt=16B, hash=32B, parallelism=1, memory=19MiB (19456 KiB), iterations=2
        return new Argon2PasswordEncoder(16, 32, 1, 19_456, 2);
    }

    @Bean
    @ConditionalOnWebApplication
    CsrfTokenRepository csrfTokenRepository() {
        HttpSessionCsrfTokenRepository repo = new HttpSessionCsrfTokenRepository();
        repo.setHeaderName(CSRF_HEADER_NAME);
        return repo;
    }

    @Bean
    @ConditionalOnWebApplication
    XorCsrfTokenRequestAttributeHandler csrfTokenRequestHandler() {
        return new XorCsrfTokenRequestAttributeHandler();
    }

    @Bean
    @ConditionalOnWebApplication
    SecurityContextRepository securityContextRepository() {
        HttpSessionSecurityContextRepository repo = new HttpSessionSecurityContextRepository();
        repo.setDisableUrlRewriting(true);
        return repo;
    }

    @Bean
    @ConditionalOnWebApplication
    SessionAuthenticationStrategy sessionAuthenticationStrategy(
        CsrfTokenRepository csrfTokenRepository,
        XorCsrfTokenRequestAttributeHandler csrfTokenRequestHandler
    ) {
        CsrfAuthenticationStrategy csrfStrategy = new CsrfAuthenticationStrategy(csrfTokenRepository);
        csrfStrategy.setRequestHandler(csrfTokenRequestHandler);
        return new CompositeSessionAuthenticationStrategy(List.of(
            new ChangeSessionIdAuthenticationStrategy(),
            csrfStrategy
        ));
    }

    @Bean
    @ConditionalOnWebApplication
    AuthenticationManager authenticationManager(
        LibraryUserDetailsService userDetailsService,
        PasswordEncoder passwordEncoder
    ) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        provider.setHideUserNotFoundExceptions(true);
        // Prevent account-status enumeration: verify Argon2id password FIRST, then check locked status.
        provider.setPreAuthenticationChecks(user -> {});
        provider.setPostAuthenticationChecks(user -> {
            if (!user.isAccountNonLocked() || !user.isEnabled()) {
                throw new LockedException("Tài khoản đã bị khóa.");
            }
        });
        return new ProviderManager(provider);
    }

    @Bean
    @ConditionalOnWebApplication
    SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        CsrfTokenRepository csrfTokenRepository,
        XorCsrfTokenRequestAttributeHandler csrfTokenRequestHandler,
        SecurityContextRepository securityContextRepository,
        JsonSecurityHandlers jsonSecurityHandlers,
        UserRepository userRepository,
        @Value("${app.origin:http://localhost:3000}") String allowedOrigin,
        @Value("${app.security.absolute-session-timeout-days:7}") long absoluteTimeoutDays
    ) throws Exception {
        OriginCheckFilter originCheckFilter = new OriginCheckFilter(allowedOrigin, jsonSecurityHandlers);
        SessionValidationFilter sessionValidationFilter = new SessionValidationFilter(
            userRepository, jsonSecurityHandlers, absoluteTimeoutDays
        );

        http
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokenRepository)
                .csrfTokenRequestHandler(csrfTokenRequestHandler)
            )
            .securityContext(sc -> sc
                .securityContextRepository(securityContextRepository)
            )
            .headers(headers -> headers
                .contentTypeOptions(Customizer.withDefaults())
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(ref -> ref.policy(
                    ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN
                ))
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(jsonSecurityHandlers)
                .accessDeniedHandler(jsonSecurityHandlers)
            )
            .addFilterBefore(originCheckFilter, CsrfFilter.class)
            .addFilterAfter(sessionValidationFilter, CsrfFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/api/v1/system/ping").permitAll()
                .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf", "/api/v1/auth/options", "/api/v1/auth/google/callback").permitAll()
                .requestMatchers(HttpMethod.POST,
                    "/api/v1/auth/register",
                    "/api/v1/auth/login",
                    "/api/v1/auth/admin/login",
                    "/api/v1/auth/forgot-password",
                    "/api/v1/auth/reset-password",
                    "/api/v1/auth/resend-verification",
                    "/api/v1/auth/verify-email",
                    "/api/v1/auth/google/start",
                    "/api/v1/books/{bookSlug}/views"
                ).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/books/**", "/api/v1/categories/**", "/api/v1/media/covers/**").permitAll()
                .requestMatchers("/api/v1/auth/me", "/api/v1/auth/logout").authenticated()
                .requestMatchers("/api/v1/account/**").hasRole("READER")
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .anyRequest().denyAll()
            );
        return http.build();
    }
}
