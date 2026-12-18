package com.store.config;

import com.store.customer.Role;
import com.store.customer.RoleName;
import com.store.customer.RoleRepository;
import com.store.customer.User;
import com.store.customer.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AppProperties appProperties;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapRunner(AppProperties appProperties,
                                UserRepository userRepository,
                                RoleRepository roleRepository,
                                PasswordEncoder passwordEncoder) {
        this.appProperties = appProperties;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = appProperties.getAdminBootstrap().getEmail();
        String password = appProperties.getAdminBootstrap().getPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return;
        }
        if (userRepository.countByRoleName(RoleName.SUPER_ADMIN) > 0) {
            return;
        }
        if (userRepository.existsByEmailIgnoreCase(email.trim())) {
            return;
        }

        Role superAdminRole = roleRepository.findByName(RoleName.SUPER_ADMIN)
                .orElseThrow(() -> new IllegalStateException("SUPER_ADMIN role missing"));

        User admin = new User();
        admin.setFirstName("Store");
        admin.setLastName("Administrator");
        admin.setEmail(email.trim().toLowerCase());
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setEmailVerified(true);
        admin.setEnabled(true);
        admin.getRoles().add(superAdminRole);
        userRepository.save(admin);

        log.info("Bootstrapped initial SUPER_ADMIN account for {}", admin.getEmail());
    }
}
