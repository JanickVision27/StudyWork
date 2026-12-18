package com.studywork.security;

import com.studywork.repository.UserRepository;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Loads portal users and maps their current role to a Spring Security authority. */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Used by the login authentication manager; AuthService reports the approval state. */
    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return toUserDetails(findUser(email));
    }

    /**
     * Used by the JWT filter. Returns null for unverified, pending or rejected
     * accounts so their existing tokens cannot authenticate, without affecting
     * the login error flow.
     */
    public UserDetails loadApprovedUserByUsername(String email) {
        com.studywork.entity.User user = findUser(email);
        return user.isEmailVerified() && user.isApproved() ? toUserDetails(user) : null;
    }

    private com.studywork.entity.User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
    }

    private UserDetails toUserDetails(com.studywork.entity.User user) {
        return org.springframework.security.core.userdetails.User
                .withUsername(user.getEmail())
                .password(user.getPassword())
                .authorities(AuthorityUtils.createAuthorityList("ROLE_" + user.getRole().name()))
                .build();
    }
}
