package com.fintech.platform.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Locale;

@Entity
@Table(name = "customers")
public class Customer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 250)
    private String email;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Customer() {
    }

    public Customer(String name, String email) {

        rename(name);

        this.email = email.trim().toLowerCase(Locale.ROOT);
        this.createdAt = Instant.now();
    }

    public void rename(String name) {
        if (name == null || name.isBlank() || name.trim().length() > 100) {
            throw new IllegalArgumentException("Invalid customer name");
        }
        this.name=name;
    }
    public Long getId(){
        return id;
    }
    public String getName(){
        return name;

    }
    public String getEmail(){
        return email;
    }
    public Instant getCreatedAt(){
        return createdAt;
    }
}