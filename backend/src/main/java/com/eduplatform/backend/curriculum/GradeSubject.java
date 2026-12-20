package com.eduplatform.backend.curriculum;

import jakarta.persistence.*;

@Entity
@Table(name = "grade_subjects")
public class GradeSubject {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "grade_id", nullable = false)
    private Long gradeId;

    @Column(name = "subject_id", nullable = false)
    private Long subjectId;

    @Column(name = "is_active", nullable = false)
    private Boolean active = false;

    public Long getId() { return id; }
    public Long getGradeId() { return gradeId; }
    public void setGradeId(Long gradeId) { this.gradeId = gradeId; }
    public Long getSubjectId() { return subjectId; }
    public void setSubjectId(Long subjectId) { this.subjectId = subjectId; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
