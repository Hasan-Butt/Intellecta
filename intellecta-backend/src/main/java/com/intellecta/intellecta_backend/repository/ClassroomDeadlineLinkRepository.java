package com.intellecta.intellecta_backend.repository;

import com.intellecta.intellecta_backend.model.ClassroomDeadlineLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClassroomDeadlineLinkRepository extends JpaRepository<ClassroomDeadlineLink, Long> {
    List<ClassroomDeadlineLink> findByUserId(Long userId);
    void deleteByUserId(Long userId);
}
