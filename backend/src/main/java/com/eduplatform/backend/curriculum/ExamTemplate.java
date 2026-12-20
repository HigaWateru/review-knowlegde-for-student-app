package com.eduplatform.backend.curriculum;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "exam_templates")
public class ExamTemplate {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "grade_subject_id", nullable = false)
    private Long gradeSubjectId;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer semester;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "default_duration_minutes", nullable = false)
    private Integer defaultDurationMinutes;

    @Column(name = "matrix_config", columnDefinition = "JSON", nullable = false)
    private String matrixConfig;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    public Long getId() { return id; }
    public Long getGradeSubjectId() { return gradeSubjectId; }
    public void setGradeSubjectId(Long gradeSubjectId) { this.gradeSubjectId = gradeSubjectId; }
    public Integer getSemester() { return semester; }
    public void setSemester(Integer semester) { this.semester = semester; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getDefaultDurationMinutes() { return defaultDurationMinutes; }
    public void setDefaultDurationMinutes(Integer defaultDurationMinutes) { this.defaultDurationMinutes = defaultDurationMinutes; }
    public String getMatrixConfig() { return matrixConfig; }
    public void setMatrixConfig(String matrixConfig) { this.matrixConfig = matrixConfig; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
