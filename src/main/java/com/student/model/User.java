package com.student.model;

public class User {

    private int id;
    private String name;
    private String email;
    private String passwordHash;
    private String authProvider;
    private String googleId;

    public User() {}

    public int getId()               { return id; }
    public String getName()          { return name; }
    public String getEmail()         { return email; }
    public String getPasswordHash()  { return passwordHash; }
    public String getAuthProvider()  { return authProvider; }
    public String getGoogleId()      { return googleId; }

    public void setId(int id)                     { this.id = id; }
    public void setName(String name)              { this.name = name; }
    public void setEmail(String email)            { this.email = email; }
    public void setPasswordHash(String hash)      { this.passwordHash = hash; }
    public void setAuthProvider(String provider)  { this.authProvider = provider; }
    public void setGoogleId(String googleId)      { this.googleId = googleId; }
}
