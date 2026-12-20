package com.eduplatform.backend.curriculum;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TopicRepository extends JpaRepository<Topic, Long> {
    List<Topic> findByChapterIdOrderByOrderIndexAsc(Long chapterId);
    List<Topic> findByChapterIdInOrderByOrderIndexAsc(List<Long> chapterIds);
}
