package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.GeneratesSchedulerRequest;
import com.intellecta.intellecta_backend.dto.response.GeneratesSchedulerResponse;
import com.intellecta.intellecta_backend.dto.response.ScheduleBlockResponse;
import com.intellecta.intellecta_backend.enums.CourseDifficulty;
import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScheduleServiceImplTest {

    @Mock private CourseRepository courseRepository;
    @InjectMocks private ScheduleServiceImpl service;

    private final LocalDate today = LocalDate.now();

    /** {@code examInDays} is relative to today; null means the course has no exam date. */
    private Course course(String name, CourseDifficulty difficulty, Integer examInDays, double plannedHours) {
        return Course.builder().courseName(name).difficulty(difficulty)
            .examDate(examInDays != null ? today.plusDays(examInDays) : null)
            .plannedHoursPerDay(plannedHours).build();
    }

    private GeneratesSchedulerResponse generate(double hoursPerDay, Course... courses) {
        when(courseRepository.findByUserIdOrderByExamDateAsc(1L)).thenReturn(List.of(courses));
        GeneratesSchedulerRequest request = new GeneratesSchedulerRequest();
        request.setAvailableHoursPerDay(hoursPerDay);

        GeneratesSchedulerResponse response = service.generate(1L, request);

        assumeTrue(today.equals(LocalDate.now()), "midnight passed during the test");
        return response;
    }

    private static List<ScheduleBlockResponse> blocksOf(GeneratesSchedulerResponse response, String courseName) {
        return response.getBlocks().stream().filter(b -> b.getCourseName().equals(courseName)).toList();
    }

    @Test
    void withoutCoursesTheScheduleIsEmptyAndFeasible() {
        GeneratesSchedulerResponse response = generate(4);

        assertThat(response.isFeasible()).isTrue();
        assertThat(response.getBlocks()).isEmpty();
        assertThat(response.getTotalRequiredHours()).isZero();
        assertThat(response.getTotalAvailableHours()).isEqualTo(28);
    }

    @ParameterizedTest
    @CsvSource({"0, 7", "1, 7", "4, 28", "16, 112", "24, 112"})
    void availableHoursAreClampedToOneToSixteenPerDay(double hoursPerDay, double weeklyHours) {
        GeneratesSchedulerResponse response =
            generate(hoursPerDay, course("Physics", CourseDifficulty.MEDIUM, 40, 0.5));

        assertThat(response.getTotalAvailableHours()).isEqualTo(weeklyHours);
    }

    @Test
    void planCoversTheNextSevenDaysStartingToday() {
        GeneratesSchedulerResponse response = generate(4, course("Physics", CourseDifficulty.MEDIUM, 40, 2));

        assertThat(response.getBlocks()).extracting(ScheduleBlockResponse::getDate)
            .containsExactlyElementsOf(IntStream.range(0, 7).mapToObj(today::plusDays).toList());
        List<String> weekdays = List.of("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun");
        assertThat(response.getBlocks()).allSatisfy(block -> assertThat(block.getDayLabel())
            .isEqualTo(weekdays.get(block.getDate().getDayOfWeek().getValue() - 1)));
    }

    @Test
    void harderCoursesGetMoreHoursForTheSameExamDate() {
        GeneratesSchedulerResponse response = generate(6.5,
            course("Easy", CourseDifficulty.EASY, 20, 1),
            course("Medium", CourseDifficulty.MEDIUM, 20, 1),
            course("Hard", CourseDifficulty.HARD, 20, 1));

        assertThat(blocksOf(response, "Easy")).hasSize(7).allMatch(b -> b.getHoursAllocated() == 1.0);
        assertThat(blocksOf(response, "Medium")).hasSize(7).allMatch(b -> b.getHoursAllocated() == 2.0);
        assertThat(blocksOf(response, "Hard")).hasSize(7).allMatch(b -> b.getHoursAllocated() == 3.5);
    }

    @Test
    void coursesWithoutDifficultyAreWeightedAsMedium() {
        GeneratesSchedulerResponse response = generate(4,
            course("Unknown", null, 20, 1),
            course("Medium", CourseDifficulty.MEDIUM, 20, 1));

        assertThat(response.getBlocks()).hasSize(14).allMatch(b -> b.getHoursAllocated() == 2.0);
    }

    @Test
    void nearerExamsGetMoreHours() {
        GeneratesSchedulerResponse response = generate(4,
            course("Soon", CourseDifficulty.MEDIUM, 10, 1),
            course("Later", CourseDifficulty.MEDIUM, 30, 1));

        assertThat(blocksOf(response, "Soon")).hasSize(7).allMatch(b -> b.getHoursAllocated() == 3.0);
        assertThat(blocksOf(response, "Later")).hasSize(7).allMatch(b -> b.getHoursAllocated() == 1.0);
    }

    @Test
    void coursesWithoutAnExamDateArePlannedAsIfTheExamWereInThirtyDays() {
        GeneratesSchedulerResponse response = generate(4,
            course("Dated", CourseDifficulty.EASY, 30, 1),
            course("Undated", CourseDifficulty.EASY, null, 1));

        assertThat(blocksOf(response, "Undated")).hasSize(7).allSatisfy(block -> {
            assertThat(block.getDaysUntilExam()).isEqualTo(30);
            assertThat(block.getHoursAllocated()).isEqualTo(2.0);
            assertThat(block.getPriority()).isEqualTo("LOW");
        });
    }

    @ParameterizedTest
    @CsvSource({"3, 12, 5.0", "4, 16, 4.0"})
    void boostWithinThreeDaysOfAnExamIsCappedPerCourse(int soon, int later, double expectedHours) {
        GeneratesSchedulerResponse response = generate(5,
            course("Soon", CourseDifficulty.MEDIUM, soon, 1),
            course("Later", CourseDifficulty.MEDIUM, later, 1));

        assertThat(blocksOf(response, "Soon").getFirst().getHoursAllocated()).isEqualTo(expectedHours);
    }

    @Test
    void examTodayIsPlannedForTodayOnly() {
        GeneratesSchedulerResponse response = generate(4, course("Physics", CourseDifficulty.EASY, 0, 1));

        assertThat(response.getBlocks()).singleElement().satisfies(block -> {
            assertThat(block.getDate()).isEqualTo(today);
            assertThat(block.getDaysUntilExam()).isZero();
            assertThat(block.getPriority()).isEqualTo("HIGH");
        });
    }

    @ParameterizedTest
    @CsvSource({
        "EASY, 7, HIGH", "EASY, 8, MEDIUM", "EASY, 21, MEDIUM", "EASY, 22, LOW",
        "MEDIUM, 7, HIGH", "MEDIUM, 8, MEDIUM", "MEDIUM, 40, MEDIUM",
        "HARD, 40, HIGH", ", 40, LOW"
    })
    void priorityDependsOnDifficultyAndDaysUntilTheExam(CourseDifficulty difficulty, int examInDays, String priority) {
        GeneratesSchedulerResponse response = generate(4, course("Physics", difficulty, examInDays, 1));

        assertThat(response.getBlocks().getFirst().getPriority()).isEqualTo(priority);
        assertThat(response.getBlocks().getFirst().getDaysUntilExam()).isEqualTo(examInDays);
    }

    @Test
    void scheduleIsFeasibleWhenRequiredHoursExactlyFit() {
        GeneratesSchedulerResponse response = generate(2, course("Physics", CourseDifficulty.MEDIUM, 40, 2));

        assertThat(response.isFeasible()).isTrue();
        assertThat(response.getTotalRequiredHours()).isEqualTo(14);
        assertThat(response.getTotalAvailableHours()).isEqualTo(14);
        assertThat(response.getWarningMessage()).isNull();
        assertThat(response.getSuggestions()).isNull();
    }

    @Test
    void tooMuchPlannedWorkProducesAWarningWithSuggestions() {
        GeneratesSchedulerResponse response = generate(2,
            course("Physics", CourseDifficulty.HARD, 5, 3),
            course("History", CourseDifficulty.EASY, null, 2));

        assertThat(response.isFeasible()).isFalse();
        assertThat(response.getTotalRequiredHours()).isEqualTo(3 * 5 + 2 * 7);
        assertThat(response.getWarningMessage()).contains("29 hours of material", "14 hours available");
        assertThat(response.getSuggestions()).hasSize(3)
            .anyMatch(s -> s.contains(String.format("%.1fh/day", 29 / 7.0)));
        assertThat(response.getBlocks()).isNotEmpty();
    }
}
