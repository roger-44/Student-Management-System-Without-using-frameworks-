package com.student.listener;

import com.student.dao.StudentDAO;
import com.student.dao.UserDAO;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.sql.SQLException;

@WebListener
public class AppStartupListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        try {
            StudentDAO.ensureTableExists();
            UserDAO.ensureTableExists();
            sce.getServletContext().log("Database schema verified successfully.");
        } catch (SQLException e) {
            sce.getServletContext().log("Deferred database schema initialization: " + e.getMessage());
        }
    }
}
