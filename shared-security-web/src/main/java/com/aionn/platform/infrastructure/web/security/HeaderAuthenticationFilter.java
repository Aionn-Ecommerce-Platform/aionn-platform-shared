package com.aionn.platform.infrastructure.web.security;

import com.aionn.platform.security.IdentityHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Populates the Spring Security context on downstream services from the
 * identity headers injected by the edge gateway (X-User-Id / X-User-Roles /
 * X-User-Permissions). If the identity service's Bearer filter already
 * authenticated the request, this filter is a no-op.
 */
public class HeaderAuthenticationFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String userId = request.getHeader(IdentityHeaders.USER_ID);
            if (userId != null && !userId.isBlank()) {
                List<GrantedAuthority> authorities = new ArrayList<>();
                String roles = request.getHeader(IdentityHeaders.USER_ROLES);
                if (roles != null && !roles.isBlank()) {
                    for (String role : roles.split(",")) {
                        String trimmed = role.trim();
                        if (!trimmed.isEmpty()) {
                            authorities.add(new SimpleGrantedAuthority(
                                    trimmed.startsWith("ROLE_") ? trimmed : "ROLE_" + trimmed));
                        }
                    }
                }
                String permissions = request.getHeader(IdentityHeaders.USER_PERMISSIONS);
                if (permissions != null && !permissions.isBlank()) {
                    for (String permission : permissions.split(",")) {
                        String trimmed = permission.trim();
                        if (!trimmed.isEmpty() && authorities.stream()
                                .noneMatch(a -> a.getAuthority().equals(trimmed))) {
                            authorities.add(new SimpleGrantedAuthority(trimmed));
                        }
                    }
                }
                var authentication = new UsernamePasswordAuthenticationToken(userId.trim(), null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        chain.doFilter(request, response);
    }
}
