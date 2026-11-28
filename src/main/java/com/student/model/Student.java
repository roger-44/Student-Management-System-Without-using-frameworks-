package com.student.model;

public class Student {

    private int id;
    private String name;
    private double marks;
    private double percentage;
    private String grade;

    public Student() {}

    public static Student createValidated(String name, double marks) {
        double percentage = Math.round((marks / 100.0) * 10000.0) / 100.0;
        Student student = new Student();
        student.setName(name.trim());
        student.setMarks(marks);
        student.setPercentage(percentage);
        student.setGrade(calculateGrade(percentage));
        return student;
    }

    public static String calculateGrade(double percentage) {
        if (percentage >= 90.0) return "A+";
        if (percentage >= 80.0) return "A";
        if (percentage >= 70.0) return "B";
        if (percentage >= 60.0) return "C";
        if (percentage >= 50.0) return "D";
        return "F";
    }

    public int getId()            { return id; }
    public String getName()       { return name; }
    public double getMarks()      { return marks; }
    public double getPercentage() { return percentage; }
    public String getGrade()      { return grade; }

    public void setId(int id)                   { this.id = id; }
    public void setName(String name)            { this.name = name; }
    public void setMarks(double marks)          { this.marks = marks; }
    public void setPercentage(double pct)       { this.percentage = pct; }
    public void setGrade(String grade)          { this.grade = grade; }
}
