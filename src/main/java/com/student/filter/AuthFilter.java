package com.student.filter;

import com.student.util.JsonUtil;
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

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(req, res);
            return;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            JsonUtil.prepareJsonResponse(response);
            JsonUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required.");
            return;
        }

        try {
            JwtUtil.Claims claims = JwtUtil.verifyToken(header.substring(7).trim());
            request.setAttribute("authUserId", claims.getUserId());
            request.setAttribute("authUsername", claims.getUsername());
            request.setAttribute("authRole", claims.getRole());
            chain.doFilter(req, res);
        } catch (IllegalArgumentException e) {
            JsonUtil.prepareJsonResponse(response);
            JsonUtil.writeError(response, HttpServletResponse.SC_UNAUTHORIZED, e.getMessage());
        }
    }
}
