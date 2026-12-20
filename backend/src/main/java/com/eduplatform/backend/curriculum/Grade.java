package com.eduplatform.backend.curriculum;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "grades")
public class Grade {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "level_number", nullable = false, unique = true)
    private Integer levelNumber;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(name = "education_stage", nullable = false, columnDefinition = "ENUM('PRIMARY','SECONDARY','HIGH_SCHOOL')")
    private String educationStage;

    @Column(name = "is_active", nullable = false)
    private Boolean active = false;

    public Long getId() { return id; }
    public Integer getLevelNumber() { return levelNumber; }
    public void setLevelNumber(Integer levelNumber) { this.levelNumber = levelNumber; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEducationStage() { return educationStage; }
    public void setEducationStage(String educationStage) { this.educationStage = educationStage; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
