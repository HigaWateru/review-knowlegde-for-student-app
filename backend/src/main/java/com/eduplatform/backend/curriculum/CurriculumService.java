package com.eduplatform.backend.curriculum;

import com.eduplatform.backend.common.config.JsonHelper;
import com.eduplatform.backend.common.exception.BusinessException;
import com.eduplatform.backend.common.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class CurriculumService {
    private final GradeRepository gradeRepo;
    private final SubjectRepository subjectRepo;
    private final GradeSubjectRepository gsRepo;
    private final ChapterRepository chapterRepo;
    private final TopicRepository topicRepo;
    private final ExamTemplateRepository templateRepo;
    private final JsonHelper jsonHelper;

    public CurriculumService(GradeRepository gradeRepo, SubjectRepository subjectRepo,
                             GradeSubjectRepository gsRepo, ChapterRepository chapterRepo,
                             TopicRepository topicRepo, ExamTemplateRepository templateRepo,
                             JsonHelper jsonHelper) {
        this.gradeRepo = gradeRepo;
        this.subjectRepo = subjectRepo;
        this.gsRepo = gsRepo;
        this.chapterRepo = chapterRepo;
        this.topicRepo = topicRepo;
        this.templateRepo = templateRepo;
        this.jsonHelper = jsonHelper;
    }

    public record GradeSubjectView(Long gradeSubjectId, Long subjectId, String subjectCode, String subjectName, boolean active) {}
    public record GradeView(Long id, Integer levelNumber, String name, String educationStage, boolean active, List<GradeSubjectView> subjects) {}
    public record TopicView(Long id, Long chapterId, Integer orderIndex, String name, String description, boolean active) {}
    public record ChapterTreeView(Long id, Long gradeSubjectId, Integer semester, Integer orderIndex, String name, boolean active, List<TopicView> topics) {}
    public record ExamTemplateView(Long id, Long gradeSubjectId, Integer semester, String name, Integer defaultDurationMinutes, JsonNode matrixConfig, boolean active) {}

    public record ToggleActiveRequest(@NotNull Boolean active) {}
    public record CreateChapterRequest(@NotNull Long gradeSubjectId, @NotNull Integer semester, @NotNull Integer orderIndex, @NotBlank String name) {}
    public record CreateTopicRequest(@NotNull Long chapterId, @NotNull Integer orderIndex, @NotBlank String name, String description) {}
    public record CreateTemplateRequest(@NotNull Long gradeSubjectId, @NotNull Integer semester, @NotBlank String name, @NotNull Integer defaultDurationMinutes, @NotNull Object matrixConfig) {}

    @Transactional(readOnly = true)
    public List<GradeView> listGrades(boolean includeInactive) {
        List<Grade> grades = includeInactive ? gradeRepo.findAllByOrderByLevelNumberAsc() : gradeRepo.findByActiveTrueOrderByLevelNumberAsc();
        Map<Long, Subject> subjectMap = subjectRepo.findAll().stream().collect(Collectors.toMap(Subject::getId, s -> s));
        List<GradeSubject> allGs = gsRepo.findAll();
        Map<Long, List<GradeSubject>> byGrade = allGs.stream().collect(Collectors.groupingBy(GradeSubject::getGradeId));

        return grades.stream().map(g -> {
            List<GradeSubjectView> subs = byGrade.getOrDefault(g.getId(), List.of()).stream()
                    .filter(gs -> includeInactive || Boolean.TRUE.equals(gs.getActive()))
                    .map(gs -> {
                        Subject s = subjectMap.get(gs.getSubjectId());
                        return new GradeSubjectView(gs.getId(), gs.getSubjectId(),
                                s != null ? s.getCode() : "", s != null ? s.getName() : "", Boolean.TRUE.equals(gs.getActive()));
                    }).toList();
            return new GradeView(g.getId(), g.getLevelNumber(), g.getName(), g.getEducationStage(), Boolean.TRUE.equals(g.getActive()), subs);
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<ChapterTreeView> getTree(Long gradeSubjectId) {
        List<Chapter> chapters = chapterRepo.findByGradeSubjectIdOrderBySemesterAscOrderIndexAsc(gradeSubjectId);
        if (chapters.isEmpty()) return List.of();
        List<Long> chapterIds = chapters.stream().map(Chapter::getId).toList();
        Map<Long, List<Topic>> byChapter = topicRepo.findByChapterIdInOrderByOrderIndexAsc(chapterIds)
                .stream().collect(Collectors.groupingBy(Topic::getChapterId));
        return chapters.stream().map(c -> new ChapterTreeView(
                c.getId(), c.getGradeSubjectId(), c.getSemester(), c.getOrderIndex(), c.getName(), Boolean.TRUE.equals(c.getActive()),
                byChapter.getOrDefault(c.getId(), List.of()).stream()
                        .map(t -> new TopicView(t.getId(), t.getChapterId(), t.getOrderIndex(), t.getName(), t.getDescription(), Boolean.TRUE.equals(t.getActive())))
                        .toList()
        )).toList();
    }

    @Transactional(readOnly = true)
    public List<ExamTemplateView> listTemplates(Long gradeSubjectId) {
        List<ExamTemplate> list = gradeSubjectId != null ? templateRepo.findByGradeSubjectId(gradeSubjectId) : templateRepo.findAll();
        return list.stream().map(t -> new ExamTemplateView(
                t.getId(), t.getGradeSubjectId(), t.getSemester(), t.getName(),
                t.getDefaultDurationMinutes(), jsonHelper.readTree(t.getMatrixConfig()), Boolean.TRUE.equals(t.getActive())
        )).toList();
    }

    @Transactional
    public GradeView toggleGrade(Long gradeId, boolean active) {
        Grade g = gradeRepo.findById(gradeId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        g.setActive(active);
        gradeRepo.save(g);
        return listGrades(true).stream().filter(v -> v.id().equals(gradeId)).findFirst().orElseThrow();
    }

    @Transactional
    public ChapterTreeView createChapter(CreateChapterRequest req) {
        gsRepo.findById(req.gradeSubjectId()).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        Chapter c = new Chapter();
        c.setGradeSubjectId(req.gradeSubjectId());
        c.setSemester(req.semester());
        c.setOrderIndex(req.orderIndex());
        c.setName(req.name().trim());
        c = chapterRepo.save(c);
        return new ChapterTreeView(c.getId(), c.getGradeSubjectId(), c.getSemester(), c.getOrderIndex(), c.getName(), true, List.of());
    }

    @Transactional
    public TopicView createTopic(CreateTopicRequest req) {
        chapterRepo.findById(req.chapterId()).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        Topic t = new Topic();
        t.setChapterId(req.chapterId());
        t.setOrderIndex(req.orderIndex());
        t.setName(req.name().trim());
        t.setDescription(req.description());
        t = topicRepo.save(t);
        return new TopicView(t.getId(), t.getChapterId(), t.getOrderIndex(), t.getName(), t.getDescription(), true);
    }

    @Transactional
    public ExamTemplateView createTemplate(CreateTemplateRequest req) {
        gsRepo.findById(req.gradeSubjectId()).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        ExamTemplate t = new ExamTemplate();
        t.setGradeSubjectId(req.gradeSubjectId());
        t.setSemester(req.semester());
        t.setName(req.name().trim());
        t.setDefaultDurationMinutes(req.defaultDurationMinutes());
        t.setMatrixConfig(jsonHelper.toJson(req.matrixConfig()));
        t = templateRepo.save(t);
        return new ExamTemplateView(t.getId(), t.getGradeSubjectId(), t.getSemester(), t.getName(),
                t.getDefaultDurationMinutes(), jsonHelper.readTree(t.getMatrixConfig()), true);
    }
}
