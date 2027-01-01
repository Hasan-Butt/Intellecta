package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.response.SubmissionDetailResponse;
import com.intellecta.intellecta_backend.enums.QuestionType;
import com.intellecta.intellecta_backend.model.Question;
import com.intellecta.intellecta_backend.model.Quiz;
import com.intellecta.intellecta_backend.model.QuizAttempt;
import com.intellecta.intellecta_backend.model.SectionalXP;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.QuizAttemptRepository;
import com.intellecta.intellecta_backend.repository.SectionalXPRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsAdmin;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsStudent;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizGradingServiceTest {

    private static final long OBJECTIVE = 10L;
    private static final long ESSAY = 11L;
    private static final long SHORT_ANSWER = 12L;

    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private UserRepository userRepository;
    @Mock private SectionalXPRepository sectionalXPRepository;
    @InjectMocks private QuizGradingService service;

    private final User user = student(1L);
    private final SectionalXP physicsXp = SectionalXP.builder().user(user).category("Physics").xp(40).build();

    @BeforeEach
    void login() {
        loginAsAdmin(9L);
    }

    @AfterEach
    void logout() {
        AuthTestSupport.logout();
    }

    /** Quiz with a 2-mark objective question, a 5-mark essay and a 3-mark short answer. */
    private static Quiz quiz() {
        return Quiz.builder().id(3L).topic("Waves").category("Physics").questions(List.of(
            Question.builder().id(OBJECTIVE).text("Pick one").questionType(QuestionType.OBJECTIVE)
                .options(List.of("A", "B")).correctOptionIndex(1).maxMarks(2).build(),
            Question.builder().id(ESSAY).text("Explain").questionType(QuestionType.DESCRIPTIVE)
                .modelAnswer("Because physics").maxMarks(5).build(),
            Question.builder().id(SHORT_ANSWER).text("Define").questionType(QuestionType.DESCRIPTIVE)
                .maxMarks(3).build())).build();
    }

    /** Attempt with the objective question answered correctly (2 marks) and the rest awaiting review. */
    private QuizAttempt pendingAttempt() {
        QuizAttempt attempt = QuizAttempt.builder().id(50L).user(user).quiz(quiz())
            .score(2).totalMarks(2).xpGained(0).status("PENDING_REVIEW")
            .userAnswers(new HashMap<>(Map.of(OBJECTIVE, 1)))
            .textAnswers(new HashMap<>(Map.of(ESSAY, "My essay"))).build();
        when(quizAttemptRepository.findById(50L)).thenReturn(Optional.of(attempt));
        return attempt;
    }

    private void attemptSaveReturnsItsArgument() {
        when(quizAttemptRepository.save(any(QuizAttempt.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static void assertNotFound(ThrowingCallable call) {
        ResponseStatusException error = catchThrowableOfType(ResponseStatusException.class, call);
        assertThat(error).isNotNull();
        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(error.getReason()).isEqualTo("Attempt not found: 50");
    }

    @Test
    void pendingSubmissionsAreThoseAwaitingReview() {
        when(quizAttemptRepository.findByStatusOrderByIdDesc("PENDING_REVIEW"))
            .thenReturn(List.of(QuizAttempt.builder().id(50L).build()));

        assertThat(service.getPendingSubmissions()).extracting(QuizAttempt::getId).containsExactly(50L);
    }

    @Test
    void detailSummarisesTheAttempt() {
        pendingAttempt();

        SubmissionDetailResponse detail = service.getSubmissionDetail(50L);

        assertThat(detail.getAttemptId()).isEqualTo(50L);
        assertThat(detail.getUserId()).isEqualTo(1L);
        assertThat(detail.getStudentName()).isEqualTo("student1");
        assertThat(detail.getQuizTopic()).isEqualTo("Waves");
        assertThat(detail.getQuizCategory()).isEqualTo("Physics");
        assertThat(detail.getObjectiveScore()).isEqualTo(2);
        assertThat(detail.getTotalMarks()).isEqualTo(2);
        assertThat(detail.getMaxMarks()).isEqualTo(10);
        assertThat(detail.isGraded()).isFalse();
        assertThat(detail.getQuestions()).extracting(SubmissionDetailResponse.QuestionView::getId)
            .containsExactly(OBJECTIVE, ESSAY, SHORT_ANSWER);
    }

    @Test
    void detailShowsTheSelectionForObjectiveAndTheTextForDescriptiveQuestions() {
        QuizAttempt attempt = pendingAttempt();
        attempt.getQuestionMarks().put(ESSAY, 4);

        List<SubmissionDetailResponse.QuestionView> questions = service.getSubmissionDetail(50L).getQuestions();

        assertThat(questions.get(0)).satisfies(q -> {
            assertThat(q.getOptions()).containsExactly("A", "B");
            assertThat(q.getSelectedOptionIndex()).isEqualTo(1);
            assertThat(q.getCorrectOptionIndex()).isEqualTo(1);
            assertThat(q.getIsCorrect()).isTrue();
            assertThat(q.getStudentAnswer()).isNull();
            assertThat(q.getAwardedMarks()).isNull();
        });
        assertThat(questions.get(1)).satisfies(q -> {
            assertThat(q.getSelectedOptionIndex()).isNull();
            assertThat(q.getStudentAnswer()).isEqualTo("My essay");
            assertThat(q.getModelAnswer()).isEqualTo("Because physics");
            assertThat(q.getAwardedMarks()).isEqualTo(4);
        });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = 0)
    void detailMarksWrongOrMissingSelectionsAsIncorrect(Integer selection) {
        QuizAttempt attempt = pendingAttempt();
        attempt.getUserAnswers().put(OBJECTIVE, selection);

        assertThat(service.getSubmissionDetail(50L).getQuestions().getFirst().getIsCorrect()).isFalse();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = 0)
    void detailCountsAnObjectiveQuestionWithoutMarksAsOne(Integer maxMarks) {
        pendingAttempt().getQuiz().getQuestions().getFirst().setMaxMarks(maxMarks);

        assertThat(service.getSubmissionDetail(50L).getMaxMarks()).isEqualTo(1 + 5 + 3);
    }

    @Test
    void detailFailsForUnknownAttempt() {
        when(quizAttemptRepository.findById(50L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.getSubmissionDetail(50L));
    }

    @Test
    void gradingCompletesTheAttemptAndAwardsFiveXpPerMark() {
        pendingAttempt();
        attemptSaveReturnsItsArgument();
        user.setXp(100);
        when(sectionalXPRepository.findByUserAndCategory(user, "Physics")).thenReturn(Optional.of(physicsXp));
        LocalDateTime before = LocalDateTime.now();

        QuizAttempt graded = service.gradeSubmission(50L, Map.of(ESSAY, 4, SHORT_ANSWER, 1));

        assertThat(graded.getQuestionMarks()).containsOnly(Map.entry(ESSAY, 4), Map.entry(SHORT_ANSWER, 1));
        assertThat(graded.getScore()).isEqualTo(2);
        assertThat(graded.getTotalMarks()).isEqualTo(2 + 4 + 1);
        assertThat(graded.getXpGained()).isEqualTo(35);
        assertThat(graded.isGraded()).isTrue();
        assertThat(graded.getStatus()).isEqualTo("COMPLETED");
        assertThat(graded.getGradedAt()).isBetween(before, LocalDateTime.now());
        assertThat(user.getXp()).isEqualTo(135);
        assertThat(physicsXp.getXp()).isEqualTo(75);
        verify(userRepository).save(user);
        verify(sectionalXPRepository).save(physicsXp);
    }

    @ParameterizedTest
    @CsvSource({"99, 5", "5, 5", "0, 0", "-3, 0"})
    void awardedMarksAreClampedToTheQuestionsRange(int requested, int awarded) {
        pendingAttempt();
        attemptSaveReturnsItsArgument();

        QuizAttempt graded = service.gradeSubmission(50L, Map.of(ESSAY, requested));

        assertThat(graded.getQuestionMarks()).containsEntry(ESSAY, awarded).containsEntry(SHORT_ANSWER, 0);
        assertThat(graded.getTotalMarks()).isEqualTo(2 + awarded);
    }

    @Test
    void marksForObjectiveOrForeignQuestionsAreIgnored() {
        pendingAttempt();
        attemptSaveReturnsItsArgument();

        QuizAttempt graded = service.gradeSubmission(50L, Map.of(OBJECTIVE, 2, 999L, 50, ESSAY, 1));

        assertThat(graded.getQuestionMarks()).containsOnlyKeys(ESSAY, SHORT_ANSWER);
        assertThat(graded.getTotalMarks()).isEqualTo(3);
    }

    @Test
    void gradingWithoutMarksStillAwardsTheObjectiveScore() {
        pendingAttempt();
        attemptSaveReturnsItsArgument();

        QuizAttempt graded = service.gradeSubmission(50L, null);

        assertThat(graded.isGraded()).isTrue();
        assertThat(graded.getTotalMarks()).isEqualTo(2);
        assertThat(user.getXp()).isEqualTo(10);
    }

    @ParameterizedTest(name = "regrading the essay from 4 to {0} leaves {1} user XP and {2} section XP")
    @CsvSource({"5, 135, 45", "1, 115, 25"})
    void regradingAdjustsXpByTheDifference(int newMarks, long expectedXp, long expectedSectionXp) {
        QuizAttempt attempt = pendingAttempt();
        attempt.setTotalMarks(6);
        attempt.setXpGained(30);
        attemptSaveReturnsItsArgument();
        user.setXp(130);
        when(sectionalXPRepository.findByUserAndCategory(user, "Physics")).thenReturn(Optional.of(physicsXp));

        service.gradeSubmission(50L, Map.of(ESSAY, newMarks));

        assertThat(user.getXp()).isEqualTo(expectedXp);
        assertThat(physicsXp.getXp()).isEqualTo(expectedSectionXp);
    }

    @Test
    void regradingWithTheSameMarksChangesNoXp() {
        QuizAttempt attempt = pendingAttempt();
        attempt.setTotalMarks(6);
        attempt.setXpGained(30);
        attemptSaveReturnsItsArgument();
        user.setXp(130);

        service.gradeSubmission(50L, Map.of(ESSAY, 4));

        assertThat(user.getXp()).isEqualTo(130);
        verifyNoInteractions(userRepository, sectionalXPRepository);
    }

    @Test
    void loweringAGradeNeverMakesXpNegative() {
        QuizAttempt attempt = pendingAttempt();
        attempt.setXpGained(50);
        attemptSaveReturnsItsArgument();
        user.setXp(15);
        physicsXp.setXp(5);
        when(sectionalXPRepository.findByUserAndCategory(user, "Physics")).thenReturn(Optional.of(physicsXp));

        service.gradeSubmission(50L, Map.of());

        assertThat(user.getXp()).isZero();
        assertThat(physicsXp.getXp()).isZero();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "  ")
    void uncategorisedQuizAwardsXpToANewGeneralSection(String category) {
        pendingAttempt().getQuiz().setCategory(category);
        attemptSaveReturnsItsArgument();
        when(sectionalXPRepository.findByUserAndCategory(user, "General")).thenReturn(Optional.empty());

        service.gradeSubmission(50L, Map.of(ESSAY, 4));

        ArgumentCaptor<SectionalXP> saved = ArgumentCaptor.forClass(SectionalXP.class);
        verify(sectionalXPRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getCategory()).isEqualTo("General");
        assertThat(saved.getValue().getXp()).isEqualTo(30);
    }

    @Test
    void gradingFailsForUnknownAttempt() {
        when(quizAttemptRepository.findById(50L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.gradeSubmission(50L, Map.of()));
        verify(quizAttemptRepository, never()).save(any());
    }

    @Test
    void studentsMayNotGrade() {
        loginAsStudent(1L);

        assertThatThrownBy(() -> service.gradeSubmission(50L, Map.of(ESSAY, 5)))
            .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(quizAttemptRepository, userRepository);
    }

    @Test
    void gradingRequiresAuthentication() {
        AuthTestSupport.logout();

        assertThatThrownBy(() -> service.gradeSubmission(50L, Map.of(ESSAY, 5)))
            .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(quizAttemptRepository, userRepository);
    }
}
