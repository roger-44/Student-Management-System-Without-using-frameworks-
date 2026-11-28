package com.student.dao;

import com.student.model.Student;
import com.student.util.DBConnection;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class StudentDAO {

    private static volatile boolean tableInitialized = false;

    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS students ("
            + "id INT AUTO_INCREMENT PRIMARY KEY, "
            + "user_id INT NULL, "
            + "name VARCHAR(100) NOT NULL, "
            + "marks DOUBLE NOT NULL, "
            + "percentage DOUBLE NOT NULL, "
            + "grade VARCHAR(5) NOT NULL, "
            + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP"
            + ")";

    public static void ensureTableExists() throws SQLException {
        if (tableInitialized) {
            return;
        }
        synchronized (StudentDAO.class) {
            if (tableInitialized) {
                return;
            }
            try (Connection conn = DBConnection.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute(CREATE_TABLE_SQL);
                if (!hasUserIdColumn(conn)) {
                    stmt.execute("ALTER TABLE students ADD COLUMN user_id INT NULL AFTER id");
                }
                tableInitialized = true;
            }
        }
    }

    private static boolean hasUserIdColumn(Connection conn) throws SQLException {
        DatabaseMetaData meta = conn.getMetaData();
        try (ResultSet cols = meta.getColumns(conn.getCatalog(), null, "students", "user_id")) {
            return cols.next();
        }
    }

    public Student addStudent(Student student, int userId) throws SQLException {
        ensureTableExists();
        String sql = "INSERT INTO students (user_id, name, marks, percentage, grade) VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            stmt.setInt(1, userId);
            stmt.setString(2, student.getName());
            stmt.setDouble(3, student.getMarks());
            stmt.setDouble(4, student.getPercentage());
            stmt.setString(5, student.getGrade());
            stmt.executeUpdate();

            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    student.setId(keys.getInt(1));
                }
            }
        }
        return student;
    }

    public List<Student> getAllStudents(int userId) throws SQLException {
        ensureTableExists();
        List<Student> students = new ArrayList<>();
        String sql = "SELECT id, name, marks, percentage, grade FROM students WHERE user_id = ? ORDER BY id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    students.add(mapRow(rs));
                }
            }
        }
        return students;
    }

    public Student getStudentById(int id, int userId) throws SQLException {
        ensureTableExists();
        String sql = "SELECT id, name, marks, percentage, grade FROM students WHERE id = ? AND user_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);
            stmt.setInt(2, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public boolean updateStudent(Student student, int userId) throws SQLException {
        ensureTableExists();
        String sql = "UPDATE students SET name = ?, marks = ?, percentage = ?, grade = ? WHERE id = ? AND user_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, student.getName());
            stmt.setDouble(2, student.getMarks());
            stmt.setDouble(3, student.getPercentage());
            stmt.setString(4, student.getGrade());
            stmt.setInt(5, student.getId());
            stmt.setInt(6, userId);

            return stmt.executeUpdate() > 0;
        }
    }

    public boolean deleteStudent(int id, int userId) throws SQLException {
        ensureTableExists();
        String sql = "DELETE FROM students WHERE id = ? AND user_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);
            stmt.setInt(2, userId);
            return stmt.executeUpdate() > 0;
        }
    }

    private static Student mapRow(ResultSet rs) throws SQLException {
        Student s = new Student();
        s.setId(rs.getInt("id"));
        s.setName(rs.getString("name"));
        s.setMarks(rs.getDouble("marks"));
        s.setPercentage(rs.getDouble("percentage"));
        s.setGrade(rs.getString("grade"));
        return s;
    }
}
