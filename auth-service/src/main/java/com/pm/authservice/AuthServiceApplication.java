package com.pm.authservice;

import com.pm.authservice.model.User;
import com.pm.authservice.repository.UserRepository;
import java.util.UUID;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootApplication
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }

    @Bean
    @Profile("local")
    ApplicationRunner seedDemoUser(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            User user = userRepository.findByEmail("testuser@test.com").orElseGet(User::new);
            if (user.getId() == null) {
                user.setId(UUID.fromString("223e4567-e89b-12d3-a456-426614174006"));
            }
            user.setEmail("testuser@test.com");
            user.setPassword(passwordEncoder.encode("password123"));
            user.setRole("ADMIN");
            userRepository.save(user);
        };
    }

}
