package com.parkassist.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "admin_bootstrap_state")
public class AdminBootstrapState {

    public static final Integer SINGLETON_ID = 1;

    @Id
    private Integer id;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected AdminBootstrapState() {
    }

    public AdminBootstrapState(Integer id, Instant completedAt) {
        this.id = id;
        this.completedAt = completedAt;
    }

    public Integer getId() {
        return id;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public boolean isCompleted() {
        return completedAt != null;
    }

    public void markCompleted() {
        if (completedAt == null) {
            completedAt = Instant.now();
        }
    }
}
