package com.student.servlet;

import com.student.dao.StudentDAO;
import com.student.model.Student;
import com.student.util.JsonUtil;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

@WebServlet("/students")
public class StudentServlet extends HttpServlet {

    private static final int MAX_NAME_LENGTH = 100;
    private final StudentDAO studentDAO = new StudentDAO();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        JsonUtil.prepareJsonResponse(response);

        try {
            List<Student> students = studentDAO.getAllStudents();
            StringBuilder json = new StringBuilder("[");
            for (int i = 0; i < students.size(); i++) {
                if (i > 0) json.append(',');
                appendStudentJson(json, students.get(i));
            }
            json.append(']');
            JsonUtil.writeJson(response, HttpServletResponse.SC_OK, json.toString());
        } catch (SQLException e) {
            log("Database error while fetching students", e);
            JsonUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to fetch students from the database.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding(StandardCharsets.UTF_8.name());
        JsonUtil.prepareJsonResponse(response);

        try {
            Map<String, String> params = JsonUtil.extractParams(request);
            Student student = parseAndValidateStudent(params.get("name"), params.get("marks"));
            Student created = studentDAO.addStudent(student);

            StringBuilder json = new StringBuilder();
            appendStudentJson(json, created);
            JsonUtil.writeJson(response, HttpServletResponse.SC_CREATED, json.toString());
        } catch (IllegalArgumentException e) {
            JsonUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            log("Database error while adding student", e);
            JsonUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to save student record.");
        }
    }

    @Override
    protected void doPut(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding(StandardCharsets.UTF_8.name());
        JsonUtil.prepareJsonResponse(response);

        try {
            Map<String, String> params = JsonUtil.extractParams(request);
            String idStr = params.get("id");
            if (idStr == null || idStr.isBlank()) {
                JsonUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, "Student ID is required.");
                return;
            }

            int id;
            try {
                id = Integer.parseInt(idStr.trim());
            } catch (NumberFormatException e) {
                JsonUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, "ID must be a valid integer.");
                return;
            }

            Student student = parseAndValidateStudent(params.get("name"), params.get("marks"));
            student.setId(id);

            if (!studentDAO.updateStudent(student)) {
                JsonUtil.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Student not found.");
                return;
            }

            StringBuilder json = new StringBuilder();
            appendStudentJson(json, student);
            JsonUtil.writeJson(response, HttpServletResponse.SC_OK, json.toString());
        } catch (IllegalArgumentException e) {
            JsonUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            log("Database error while updating student", e);
            JsonUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to update student record.");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        JsonUtil.prepareJsonResponse(response);

        String idStr = request.getParameter("id");
        if (idStr == null || idStr.isBlank()) {
            JsonUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, "Student ID is required.");
            return;
        }

        int id;
        try {
            id = Integer.parseInt(idStr.trim());
        } catch (NumberFormatException e) {
            JsonUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, "ID must be a valid integer.");
            return;
        }

        try {
            if (!studentDAO.deleteStudent(id)) {
                JsonUtil.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Student not found.");
                return;
            }
            JsonUtil.writeJson(response, HttpServletResponse.SC_OK, "{\"message\":\"Student deleted successfully!\"}");
        } catch (SQLException e) {
            log("Database error while deleting student", e);
            JsonUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to delete student record.");
        }
    }

    private static Student parseAndValidateStudent(String rawName, String rawMarks) {
        if (rawName == null || rawName.isBlank() || rawMarks == null || rawMarks.isBlank()) {
            throw new IllegalArgumentException("Name and marks are required.");
        }
        String trimmedName = rawName.trim();
        if (trimmedName.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Name must be 100 characters or fewer.");
        }

        double marks;
        try {
            marks = Double.parseDouble(rawMarks.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Marks must be a valid number.");
        }

        if (Double.isNaN(marks) || Double.isInfinite(marks) || marks < 0.0 || marks > 100.0) {
            throw new IllegalArgumentException("Marks must be between 0 and 100.");
        }

        return Student.createValidated(trimmedName, marks);
    }

    private static void appendStudentJson(StringBuilder sb, Student s) {
        sb.append("{\"id\":").append(s.getId())
          .append(",\"name\":\"").append(JsonUtil.escapeJson(s.getName())).append('"')
          .append(",\"marks\":").append(s.getMarks())
          .append(",\"percentage\":").append(s.getPercentage())
          .append(",\"grade\":\"").append(JsonUtil.escapeJson(s.getGrade())).append('"')
          .append('}');
    }
}
