package com.intellecta.intellecta_backend.config;

import com.intellecta.intellecta_backend.service.CourseSubjectLinker;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Links courses saved before Course.subject existed. Does nothing once all are linked. */
@Component
@RequiredArgsConstructor
public class CourseSubjectBackfill implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CourseSubjectBackfill.class);

    private final CourseSubjectLinker courseSubjectLinker;

    @Override
    public void run(ApplicationArguments args) {
        int linked = courseSubjectLinker.linkCoursesWithoutSubject();
        if (linked > 0) log.info("Linked {} existing course(s) to coverage tracker subjects", linked);
    }
}
