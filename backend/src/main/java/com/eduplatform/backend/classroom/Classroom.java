package com.eduplatform.backend.classroom;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "classrooms")
public class Classroom {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "teacher_id", nullable = false)
    private Long teacherId;

    @Column(name = "grade_subject_id", nullable = false)
    private Long gradeSubjectId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "school_year", nullable = false, length = 20)
    private String schoolYear = "2026-2027";

    @Column(name = "join_code", nullable = false, unique = true, length = 10)
    private String joinCode;

    @Column(nullable = false, columnDefinition = "ENUM('ACTIVE','ARCHIVED')")
    private String status = "ACTIVE";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist void onCreate() { Instant now = Instant.now(); createdAt = now; updatedAt = now; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getTeacherId() { return teacherId; }
    public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
    public Long getGradeSubjectId() { return gradeSubjectId; }
    public void setGradeSubjectId(Long gradeSubjectId) { this.gradeSubjectId = gradeSubjectId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSchoolYear() { return schoolYear; }
    public void setSchoolYear(String schoolYear) { this.schoolYear = schoolYear; }
    public String getJoinCode() { return joinCode; }
    public void setJoinCode(String joinCode) { this.joinCode = joinCode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
}
