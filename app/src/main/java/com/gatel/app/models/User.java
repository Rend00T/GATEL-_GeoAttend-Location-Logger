package com.gatel.app.models;

public final class User {
    public final long id;
    public final String identifier, name, email, role, photo;

    public User(long id, String identifier, String name, String email, String role, String photo) {
        this.id = id;
        this.identifier = identifier;
        this.name = name;
        this.email = email;
        this.role = role;
        this.photo = photo == null ? "" : photo;
    }
}