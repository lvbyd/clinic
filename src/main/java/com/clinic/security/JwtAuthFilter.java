package com.clinic.security;

import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysUserMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtils jwtUtils;
    private final PermissionService permissionService;
    private final SysUserMapper userMapper;

    public JwtAuthFilter(JwtUtils jwtUtils, PermissionService permissionService, SysUserMapper userMapper) {
        this.jwtUtils = jwtUtils;
        this.permissionService = permissionService;
        this.userMapper = userMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                Claims claims = jwtUtils.parse(token);
                Long userId = Long.valueOf(claims.getSubject());
                SysUser user = userMapper.selectById(userId);
                if (user == null || user.getStatus() == null || user.getStatus() != 1) {
                    SecurityContextHolder.clearContext();
                } else if (mustChangePasswordFirst(request, user)) {
                    SecurityContextHolder.clearContext();
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setCharacterEncoding("UTF-8");
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"code\":403,\"msg\":\"请先修改初始密码后再使用系统\"}");
                    return;
                } else {
                    String username = claims.get("username", String.class);
                    String roleCode = claims.get("role", String.class);
                    LoginUser loginUser = new LoginUser(userId, username, user.getRealName(), roleCode,
                            permissionService.permissionsOf(roleCode));
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean mustChangePasswordFirst(HttpServletRequest request, SysUser user) {
        if (user.getMustChangePassword() == null || user.getMustChangePassword() != 1) {
            return false;
        }
        String uri = request.getRequestURI();
        return uri != null && uri.startsWith("/api/") && !uri.startsWith("/api/auth/");
    }
}
