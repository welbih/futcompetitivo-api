package com.datadynecode.futcompetitivo.api.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration

public class ResourceServerConfig {

    @Bean
    @Order(2)
    public SecurityFilterChain resourceServerSecurityFilterChain(HttpSecurity http) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
            .cors(Customizer.withDefaults())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers(HttpMethod.GET, "/jogadores/{id}/estatisticas").permitAll()
                .requestMatchers(HttpMethod.GET, "/campeonatos/{id}/eventos").permitAll()
                .requestMatchers(HttpMethod.DELETE, "/campeonatos/{id}/participantes/{participanteId}/desistencia").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/x1/{id}", "/campeonatos/{id}",
                        "/jogadores/{id}", "/equipes/{id}", "/organizacoes/{id}").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/organizacoes/{id}").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/campeonatos/{id}/identificacao").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/organizacoes").authenticated()
                .requestMatchers(HttpMethod.POST, "/campeonatos/{id}/iniciar/grupos", "/campeonatos/{id}/iniciar/liga-parcial/manual",
                        "/campeonatos/{id}/iniciar/eliminatorio/manual").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/campeonatos/{id}/mata-mata",
                        "/campeonatos/{id}/rodadas/{rodadaId}/iniciar",
                        "/campeonatos/{id}/participantes/{participanteId}/desistir").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/campeonatos/{id}/mata-mata/vagas").hasRole("ADMIN")
                .requestMatchers(HttpMethod.HEAD, "/campeonatos/{id}/mata-mata/vagas").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/jogadores/{id}/ativar", "/equipes/{id}/ativar").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/jogadores/{id}", "/equipes/{id}").authenticated()
                .requestMatchers(HttpMethod.GET, "/**").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/**").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(resource -> resource.jwt(jwt ->
                jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
            .build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("authorities");
        authorities.setAuthorityPrefix("");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${cors.origins}") String origins) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream(origins.split(","))
            .map(String::trim).filter(origin -> !origin.isEmpty()).toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Last-Event-ID"));
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
