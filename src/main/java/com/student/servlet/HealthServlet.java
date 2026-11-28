package com.student.servlet;

import com.student.util.DBConnection;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;

@WebServlet("/health")
public class HealthServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        boolean dbUp = false;
        try (Connection conn = DBConnection.getConnection()) {
            dbUp = conn != null && conn.isValid(3);
        } catch (SQLException e) {
            log("Health check database probe failed", e);
        }

        response.setStatus(dbUp ? HttpServletResponse.SC_OK : HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        PrintWriter out = response.getWriter();
        out.print("{\"status\":\"" + (dbUp ? "ok" : "degraded") + "\",\"database\":\""
                + (dbUp ? "connected" : "disconnected") + "\"}");
        out.flush();
    }
}
