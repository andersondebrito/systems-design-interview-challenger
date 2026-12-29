package io.github.systemsdesignchallenger.rag.adapters.in.security;

import io.github.systemsdesignchallenger.rag.config.AppProperties;
import io.github.systemsdesignchallenger.rag.domain.ActorId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
            .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").permitAll()
            .requestMatchers("/api/v1/ops/**").hasRole("OPERATOR")
            .requestMatchers(HttpMethod.POST, "/api/v1/knowledge/documents").hasAnyRole("ADMIN", "OWNER")
            .requestMatchers(HttpMethod.PATCH, "/api/v1/knowledge/documents/*/acl").hasAnyRole("ADMIN", "OWNER")
            .requestMatchers(HttpMethod.DELETE, "/api/v1/knowledge/documents/*").hasAnyRole("ADMIN", "OWNER")
            .requestMatchers(HttpMethod.POST, "/api/v1/ask").hasAnyRole("ADMIN", "OWNER", "READER")
            .anyRequest().authenticated())
        .httpBasic(Customizer.withDefaults());
    return http.build();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  UserDetailsService userDetailsService(AppProperties properties, PasswordEncoder encoder) {
    List<UserDetails> users = new ArrayList<>();
    for (AppProperties.Client client : properties.clients()) {
      ActorId.parse(client.username());
      users.add(User.withUsername(client.username())
          .password(encoder.encode(client.password()))
          .roles(client.role())
          .build());
    }
    return new InMemoryUserDetailsManager(users);
  }
}
