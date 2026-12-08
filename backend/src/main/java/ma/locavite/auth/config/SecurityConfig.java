package ma.locavite.auth.config;

import jakarta.servlet.http.HttpServletResponse;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.payment.cmi.filter.CmiWebhookFilter;
import ma.locavite.payment.cmi.filter.IdempotencyFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final UserRepository userRepository;
    private final boolean requireHttps;
<<<<<<< Updated upstream
    private final List<String> corsAllowedOrigins;

    public SecurityConfig(UserRepository userRepository,
                          @Value("${security.require-https:true}") boolean requireHttps) {
        this(userRepository, requireHttps,
                "http://localhost:4200,http://localhost:4300,https://locavite.ma,https://staging.locavite.ma");
    }

    @Autowired
    public SecurityConfig(
            UserRepository userRepository,
            @Value("${security.require-https:true}") boolean requireHttps,
            @Value("${security.cors.allowed-origins:http://localhost:4200,http://localhost:4300,https://locavite.ma,https://staging.locavite.ma}") String corsAllowedOrigins) {
        this.userRepository = userRepository;
        this.requireHttps = requireHttps;
        this.corsAllowedOrigins = Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
=======
    private final java.util.List<String> allowedOrigins;

    public SecurityConfig(UserRepository userRepository,
                          @Value("${security.require-https:true}") boolean requireHttps,
                          @Value("${app.cors.allowed-origins:http://localhost:4200,http://127.0.0.1:4200,http://localhost:8080,http://127.0.0.1:8080}") String allowedOriginsCsv) {
        this.userRepository = userRepository;
        this.requireHttps = requireHttps;
        this.allowedOrigins = java.util.Arrays.stream(allowedOriginsCsv.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
>>>>>>> Stashed changes
                .toList();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public UserDetailsService userDetailsService() {
        return username -> userRepository.findByEmail(username)
                .orElseThrow(() -> new UsernameNotFoundException("Utilisateur non trouvé avec l'email : " + username));
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService());
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            CmiWebhookFilter cmiWebhookFilter,
            IdempotencyFilter idempotencyFilter) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(Customizer.withDefaults())
            .headers(headers -> {
                headers.frameOptions(frame -> frame.deny());
                headers.contentTypeOptions(Customizer.withDefaults());
                headers.referrerPolicy(referrer -> referrer.policy(
                    org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN));
                headers.permissionsPolicy(permissions -> permissions.policy("camera=(), microphone=(), geolocation=()"));
                headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                    "default-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'self'"));
            })
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers
                .frameOptions(frame -> frame.deny())
                .contentTypeOptions(Customizer.withDefaults())
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; frame-ancestors 'none'; object-src 'none'"))
                .permissionsPolicy(permissions -> permissions.policy("geolocation=(), microphone=(), camera=()"))
            )
            .authenticationProvider(authenticationProvider())
            .requiresChannel(channel -> {
                if (requireHttps) {
                    channel.requestMatchers("/api/payments/**").requiresSecure();
                    channel.requestMatchers("/api/public/invoices/**").requiresSecure();
                    channel.requestMatchers("/api/notifications/twilio/whatsapp/**").requiresSecure();
                    channel.requestMatchers("/api/iot/**").requiresSecure();
                }
            })
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/public/invoices/**").permitAll()
                .requestMatchers("/api/payments/cmi/callback", "/api/payments/cmi/webhook").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/notifications/twilio/whatsapp/status").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/push/vapid-public-key").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/iot/location").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/reservations/quote").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/reservations/*/contract/digital").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/brands", "/api/categories").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/seasons", "/api/seasons/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/sale-listings", "/api/sale-listings/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/sale-listings/*/contact").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/chatbot/message", "/api/chatbot/escalate").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/chatbot/faq").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/recommendations/similar/**").permitAll()
<<<<<<< Updated upstream
                .requestMatchers(HttpMethod.GET, "/api/vehicles", "/api/vehicles/**").permitAll()
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html").permitAll()
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info", "/actuator/metrics", "/actuator/metrics/**").permitAll()
=======
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/vehicles", "/api/vehicles/**").permitAll()
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info", "/actuator/metrics", "/actuator/metrics/**").permitAll()
                .requestMatchers("/actuator/**").authenticated()
>>>>>>> Stashed changes
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"timestamp\":\"" + LocalDateTime.now() + "\",\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Authentification requise\"}");
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"timestamp\":\"" + LocalDateTime.now() + "\",\"status\":403,\"error\":\"Forbidden\",\"message\":\"Accès refusé\"}");
                })
            )
            .addFilterBefore(cmiWebhookFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(idempotencyFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public org.springframework.web.cors.CorsConfigurationSource corsConfigurationSource() {
        org.springframework.web.cors.CorsConfiguration configuration = new org.springframework.web.cors.CorsConfiguration();
<<<<<<< Updated upstream
        configuration.setAllowedOriginPatterns(corsAllowedOrigins);
        configuration.setAllowedMethods(java.util.List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(java.util.List.of("Authorization", "Content-Type", "Idempotency-Key", "Accept", "Origin"));
=======
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(java.util.List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(java.util.List.of("Authorization", "Content-Type", "Accept", "Origin", "X-Requested-With"));
>>>>>>> Stashed changes
        configuration.setAllowCredentials(true);
        org.springframework.web.cors.UrlBasedCorsConfigurationSource source = new org.springframework.web.cors.UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
