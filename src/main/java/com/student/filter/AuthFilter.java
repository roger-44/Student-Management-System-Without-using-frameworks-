package com.student.filter;

import com.student.util.HttpUtil;
import com.student.util.JwtUtil;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

public class AuthFilter implements Filter {

    public static final String ATTR_USER_ID = "authUserId";
    public static final String ATTR_USER_EMAIL = "authUserEmail";
    public static final String ATTR_USER_NAME = "authUserName";

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(req, res);
            return;
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            HttpUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED,
                    "Authentication required. Please sign in.");
            return;
        }

        String token = authHeader.substring("Bearer ".length()).trim();
        try {
            JwtUtil.Claims claims = JwtUtil.verifyToken(token);
            request.setAttribute(ATTR_USER_ID, claims.userId());
            request.setAttribute(ATTR_USER_EMAIL, claims.email());
            request.setAttribute(ATTR_USER_NAME, claims.name());
            chain.doFilter(req, res);
        } catch (IllegalArgumentException e) {
            HttpUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, e.getMessage());
        }
    }
}
