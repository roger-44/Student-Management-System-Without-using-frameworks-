package com.student.servlet;

import com.student.dao.StudentDAO;
import com.student.filter.AuthFilter;
import com.student.model.Student;
import com.student.util.HttpUtil;
import com.student.util.JsonUtil;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@WebServlet("/students")
public class StudentServlet extends HttpServlet {

    private static final int MAX_NAME_LENGTH = 100;
    private final StudentDAO studentDAO = new StudentDAO();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        int userId = requireUserId(request);
        try {
            List<Student> students = studentDAO.getAllStudents(userId);
            List<Map<String, Object>> payload = new ArrayList<>(students.size());
            for (Student s : students) {
                payload.add(toStudentMap(s));
            }
            HttpUtil.writeJson(response, HttpServletResponse.SC_OK, payload);
        } catch (SQLException e) {
            log("Database error while fetching students", e);
            HttpUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to fetch students from the database.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        int userId = requireUserId(request);
        try {
            Map<String, String> params = extractParams(request);
            Student student = parseAndValidateStudent(params.get("name"), params.get("marks"));
            Student created = studentDAO.addStudent(student, userId);
            HttpUtil.writeJson(response, HttpServletResponse.SC_CREATED, toStudentMap(created));
        } catch (IllegalArgumentException e) {
            HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            log("Database error while adding student", e);
            HttpUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to save student record.");
        }
    }

    @Override
    protected void doPut(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        int userId = requireUserId(request);
        try {
            Map<String, String> params = extractParams(request);
            String idStr = params.get("id");
            if (idStr == null || idStr.isBlank()) {
                HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, "Student ID is required.");
                return;
            }

            int id;
            try {
                id = Integer.parseInt(idStr.trim());
            } catch (NumberFormatException e) {
                HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, "ID must be a valid integer.");
                return;
            }

            Student student = parseAndValidateStudent(params.get("name"), params.get("marks"));
            student.setId(id);

            if (!studentDAO.updateStudent(student, userId)) {
                HttpUtil.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Student not found.");
                return;
            }

            HttpUtil.writeJson(response, HttpServletResponse.SC_OK, toStudentMap(student));
        } catch (IllegalArgumentException e) {
            HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            log("Database error while updating student", e);
            HttpUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to update student record.");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        int userId = requireUserId(request);
        String idStr = request.getParameter("id");
        if (idStr == null || idStr.isBlank()) {
            HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, "Student ID is required.");
            return;
        }

        int id;
        try {
            id = Integer.parseInt(idStr.trim());
        } catch (NumberFormatException e) {
            HttpUtil.writeError(response, HttpServletResponse.SC_BAD_REQUEST, "ID must be a valid integer.");
            return;
        }

        try {
            if (!studentDAO.deleteStudent(id, userId)) {
                HttpUtil.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Student not found.");
                return;
            }
            HttpUtil.writeJson(response, HttpServletResponse.SC_OK, Map.of("message", "Student deleted successfully!"));
        } catch (SQLException e) {
            log("Database error while deleting student", e);
            HttpUtil.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to delete student record.");
        }
    }

    private static int requireUserId(HttpServletRequest request) {
        Object attr = request.getAttribute(AuthFilter.ATTR_USER_ID);
        if (!(attr instanceof Integer userId)) {
            throw new IllegalStateException("Authenticated user missing on request.");
        }
        return userId;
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

    private static Map<String, String> extractParams(HttpServletRequest request) throws IOException {
        Map<String, String> params = new HashMap<>();

        request.getParameterMap().forEach((k, v) -> {
            if (v != null && v.length > 0) {
                params.put(k, v[0]);
            }
        });
        if (!params.isEmpty()) {
            return params;
        }

        String body = HttpUtil.readBody(request);
        if (body.isBlank()) {
            return params;
        }

        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase().contains("application/json")) {
            Map<String, Object> parsed = JsonUtil.parseObject(body);
            for (Map.Entry<String, Object> entry : parsed.entrySet()) {
                if (entry.getValue() != null) {
                    params.put(entry.getKey(), String.valueOf(entry.getValue()));
                }
            }
        } else {
            for (String pair : body.split("&")) {
                if (pair.isEmpty()) continue;
                String[] kv = pair.split("=", 2);
                String key = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
                String value = kv.length == 2 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
                params.put(key, value);
            }
        }
        return params;
    }

    private static Map<String, Object> toStudentMap(Student s) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", s.getId());
        map.put("name", s.getName());
        map.put("marks", s.getMarks());
        map.put("percentage", s.getPercentage());
        map.put("grade", s.getGrade());
        return map;
    }
}
