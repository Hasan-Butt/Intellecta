package com.intellecta.intellecta_backend.repository;

import com.intellecta.intellecta_backend.model.ClassroomCourseLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClassroomCourseLinkRepository extends JpaRepository<ClassroomCourseLink, Long> {
    List<ClassroomCourseLink> findByUserId(Long userId);
    void deleteByUserId(Long userId);
}
