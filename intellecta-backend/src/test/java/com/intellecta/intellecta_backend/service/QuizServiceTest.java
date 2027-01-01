package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.QuizSubmissionRequest;
import com.intellecta.intellecta_backend.enums.QuestionType;
import com.intellecta.intellecta_backend.model.Question;
import com.intellecta.intellecta_backend.model.Quiz;
import com.intellecta.intellecta_backend.model.QuizAttempt;
import com.intellecta.intellecta_backend.model.SectionalXP;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.QuizAttemptRepository;
import com.intellecta.intellecta_backend.repository.QuizRepository;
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
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsStudent;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

    @Mock private QuizRepository quizRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private UserRepository userRepository;
    @Mock private SectionalXPRepository sectionalXPRepository;
    @Mock private NotificationService notificationService;
    @InjectMocks private QuizService service;

    private final User user = student(1L);

    @BeforeEach
    void login() {
        loginAsStudent(1L);
    }

    @AfterEach
    void logout() {
        AuthTestSupport.logout();
    }

    private static Question objective(long id, int correctOption, Integer maxMarks) {
        return Question.builder().id(id).questionType(QuestionType.OBJECTIVE)
            .correctOptionIndex(correctOption).maxMarks(maxMarks).build();
    }

    private static Question descriptive(long id, int maxMarks) {
        return Question.builder().id(id).questionType(QuestionType.DESCRIPTIVE).maxMarks(maxMarks).build();
    }

    private static Quiz quiz(Question... questions) {
        return Quiz.builder().id(3L).topic("Waves").category("Physics").questions(List.of(questions)).build();
    }

    private static QuizSubmissionRequest answers(Map<Long, Integer> answers) {
        return new QuizSubmissionRequest(1L, 3L, answers, null, null);
    }

    private static long epochMillisBeforeNow(long seconds) {
        return System.currentTimeMillis() - seconds * 1000;
    }

    private void submittable(Quiz quiz) {
        when(quizRepository.findById(3L)).thenReturn(Optional.of(quiz));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
    }

    private void attemptSaveReturnsItsArgument() {
        when(quizAttemptRepository.save(any(QuizAttempt.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static void assertRejected(ThrowingCallable call, HttpStatus status, String reason) {
        ResponseStatusException error = catchThrowableOfType(ResponseStatusException.class, call);
        assertThat(error).isNotNull();
        assertThat(error.getStatusCode()).isEqualTo(status);
        assertThat(error.getReason()).isEqualTo(reason);
    }

    private void assertNothingWasAwarded() {
        assertThat(user.getXp()).isZero();
        verify(userRepository, never()).save(any());
        verifyNoInteractions(sectionalXPRepository);
    }

    @Test
    void listHidesQuizzesTheUserAlreadyAttempted() {
        when(quizRepository.findAllWithQuestions()).thenReturn(List.of(
            Quiz.builder().id(3L).topic("Waves").build(), Quiz.builder().id(4L).topic("Optics").build()));
        when(quizAttemptRepository.existsByUserIdAndQuizId(1L, 3L)).thenReturn(true);
        when(quizAttemptRepository.existsByUserIdAndQuizId(1L, 4L)).thenReturn(false);

        assertThat(service.getAllQuizzes(1L)).extracting(Quiz::getId).containsExactly(4L);
    }

    @Test
    void listWithoutUserReturnsEveryQuiz() {
        when(quizRepository.findAllWithQuestions()).thenReturn(List.of(
            Quiz.builder().id(3L).build(), Quiz.builder().id(4L).build()));

        assertThat(service.getAllQuizzes(null)).extracting(Quiz::getId).containsExactly(3L, 4L);
        verifyNoInteractions(quizAttemptRepository);
    }

    @Test
    void listRefusesAnotherUsersId() {
        assertThatThrownBy(() -> service.getAllQuizzes(2L)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createLinksQuestionsToTheSavedQuizAndAnnouncesIt() {
        Question question = objective(10L, 1, 1);
        Quiz request = Quiz.builder().topic("Waves").questions(List.of(question)).build();
        Quiz persisted = Quiz.builder().id(3L).topic("Waves").build();
        when(quizRepository.save(any(Quiz.class))).thenReturn(persisted);

        Quiz created = service.createQuiz(request);

        assertThat(created).isSameAs(persisted);
        assertThat(question.getQuiz()).isSameAs(persisted);
        assertThat(created.getQuestions()).extracting(Question::getId).containsExactly(10L);
        verify(quizRepository, times(2)).save(any());
        verify(notificationService).sendNotification(
            anyString(), contains("Waves"), eq("QUIZ"), eq("/quiz"), isNull());
    }

    @Test
    void createWithoutQuestionsSavesOnce() {
        Quiz request = Quiz.builder().topic("Waves").build();
        when(quizRepository.save(any(Quiz.class))).thenAnswer(call -> call.getArgument(0));

        assertThat(service.createQuiz(request)).isSameAs(request);
        verify(quizRepository).save(any());
    }

    @Test
    void createSucceedsEvenIfTheNotificationFails() {
        Quiz request = Quiz.builder().topic("Waves").build();
        when(quizRepository.save(any(Quiz.class))).thenAnswer(call -> call.getArgument(0));
        when(notificationService.sendNotification(any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("notifications down"));

        assertThat(service.createQuiz(request)).isSameAs(request);
    }

    @Test
    void getWithoutUserDoesNotLookUpAttempts() {
        when(quizRepository.findById(3L)).thenReturn(Optional.of(quiz()));

        assertThat(service.getQuizById(3L).getAttempted()).isNull();
        verifyNoInteractions(quizAttemptRepository);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void getForUserTellsWhetherTheQuizWasAttempted(boolean attempted) {
        when(quizRepository.findById(3L)).thenReturn(Optional.of(quiz()));
        when(quizAttemptRepository.existsByUserIdAndQuizId(1L, 3L)).thenReturn(attempted);

        assertThat(service.getQuizById(3L, 1L).getAttempted()).isEqualTo(attempted);
    }

    @Test
    void getFailsForUnknownQuiz() {
        when(quizRepository.findById(3L)).thenReturn(Optional.empty());

        assertRejected(() -> service.getQuizById(3L), HttpStatus.NOT_FOUND, "Quiz not found: 3");
    }

    @Test
    void getRefusesAnotherUsersId() {
        when(quizRepository.findById(3L)).thenReturn(Optional.of(quiz()));

        assertThatThrownBy(() -> service.getQuizById(3L, 2L)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void objectiveQuizIsGradedImmediatelyAndAwardsFiveXpPerMark() {
        submittable(quiz(objective(10L, 0, 2), objective(11L, 1, 3), objective(12L, 2, 4)));
        attemptSaveReturnsItsArgument();
        user.setXp(100);
        SectionalXP physicsXp = SectionalXP.builder().user(user).category("Physics").xp(40).build();
        when(sectionalXPRepository.findByUserAndCategory(user, "Physics")).thenReturn(Optional.of(physicsXp));
        LocalDateTime before = LocalDateTime.now();

        QuizAttempt attempt = service.submitQuiz(answers(Map.of(10L, 0, 11L, 1, 12L, 0)));

        assertThat(attempt.getScore()).isEqualTo(5);
        assertThat(attempt.getTotalMarks()).isEqualTo(5);
        assertThat(attempt.getTotalQuestions()).isEqualTo(3);
        assertThat(attempt.getXpGained()).isEqualTo(25);
        assertThat(attempt.isGraded()).isTrue();
        assertThat(attempt.getStatus()).isEqualTo("COMPLETED");
        assertThat(attempt.getUser()).isSameAs(user);
        assertThat(attempt.getUserAnswers()).containsEntry(12L, 0);
        assertThat(attempt.getEndTime()).isBetween(before, LocalDateTime.now());
        assertThat(user.getXp()).isEqualTo(125);
        assertThat(physicsXp.getXp()).isEqualTo(65);
        verify(sectionalXPRepository).save(physicsXp);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = 0)
    void objectiveQuestionsWithoutMarksAreWorthOne(Integer maxMarks) {
        submittable(quiz(objective(10L, 0, maxMarks)));
        attemptSaveReturnsItsArgument();

        assertThat(service.submitQuiz(answers(Map.of(10L, 0))).getScore()).isEqualTo(1);
    }

    @Test
    void unansweredQuizScoresZeroAndStoresEmptyAnswers() {
        submittable(quiz(objective(10L, 0, 2)));
        attemptSaveReturnsItsArgument();

        QuizAttempt attempt = service.submitQuiz(answers(null));

        assertThat(attempt.getScore()).isZero();
        assertThat(attempt.getXpGained()).isZero();
        assertThat(attempt.getUserAnswers()).isEmpty();
        assertThat(attempt.getTextAnswers()).isEmpty();
    }

    @Test
    void quizWithoutQuestionsIsGradedWithZeroXp() {
        submittable(Quiz.builder().id(3L).topic("Waves").category("Physics").build());
        attemptSaveReturnsItsArgument();

        QuizAttempt attempt = service.submitQuiz(answers(Map.of(10L, 0)));

        assertThat(attempt.getTotalQuestions()).isZero();
        assertThat(attempt.getScore()).isZero();
        assertThat(attempt.isGraded()).isTrue();
        assertThat(user.getXp()).isZero();
    }

    @Test
    void quizWithADescriptiveQuestionWaitsForReviewWithoutAwardingXp() {
        submittable(quiz(objective(10L, 0, 2), descriptive(11L, 5)));
        attemptSaveReturnsItsArgument();

        QuizAttempt attempt = service.submitQuiz(
            new QuizSubmissionRequest(1L, 3L, Map.of(10L, 0), Map.of(11L, "Light bends"), null));

        assertThat(attempt.isGraded()).isFalse();
        assertThat(attempt.getStatus()).isEqualTo("PENDING_REVIEW");
        assertThat(attempt.getScore()).isEqualTo(2);
        assertThat(attempt.getXpGained()).isZero();
        assertThat(attempt.getTextAnswers()).containsEntry(11L, "Light bends");
        assertNothingWasAwarded();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void firstXpInAnUncategorisedQuizCreatesTheGeneralSection(String category) {
        Quiz quiz = quiz(objective(10L, 0, 2));
        quiz.setCategory(category);
        submittable(quiz);
        attemptSaveReturnsItsArgument();
        when(sectionalXPRepository.findByUserAndCategory(user, "General")).thenReturn(Optional.empty());

        service.submitQuiz(answers(Map.of(10L, 0)));

        ArgumentCaptor<SectionalXP> saved = ArgumentCaptor.forClass(SectionalXP.class);
        verify(sectionalXPRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getCategory()).isEqualTo("General");
        assertThat(saved.getValue().getXp()).isEqualTo(10);
    }

    @Test
    void attemptIsStoredBeforeXpIsAwarded() {
        submittable(quiz(objective(10L, 0, 2)));
        attemptSaveReturnsItsArgument();

        service.submitQuiz(answers(Map.of(10L, 0)));

        InOrder order = inOrder(quizAttemptRepository, userRepository, sectionalXPRepository);
        order.verify(quizAttemptRepository).save(any());
        order.verify(userRepository).save(user);
        order.verify(sectionalXPRepository).save(any());
    }

    @Test
    void secondAttemptIsRejected() {
        when(quizAttemptRepository.existsByUserIdAndQuizId(1L, 3L)).thenReturn(true);

        assertRejected(() -> service.submitQuiz(answers(Map.of(10L, 0))),
            HttpStatus.BAD_REQUEST, "Quiz already attempted by this user.");
        verify(quizAttemptRepository, never()).save(any());
        assertNothingWasAwarded();
    }

    @Test
    void concurrentDuplicateAttemptIsRejectedWithoutXp() {
        submittable(quiz(objective(10L, 0, 2)));
        when(quizAttemptRepository.save(any(QuizAttempt.class)))
            .thenThrow(new DataIntegrityViolationException("unique constraint"));

        assertRejected(() -> service.submitQuiz(answers(Map.of(10L, 0))),
            HttpStatus.BAD_REQUEST, "Quiz already attempted by this user.");
        assertNothingWasAwarded();
    }

    @Test
    void submitRefusesAnotherUsersId() {
        loginAsStudent(2L);

        assertThatThrownBy(() -> service.submitQuiz(answers(Map.of(10L, 0))))
            .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(quizRepository, quizAttemptRepository, userRepository);
    }

    @Test
    void submitFailsForUnknownQuiz() {
        when(quizRepository.findById(3L)).thenReturn(Optional.empty());

        assertRejected(() -> service.submitQuiz(answers(Map.of())), HttpStatus.NOT_FOUND, "Quiz not found: 3");
    }

    @Test
    void submitFailsForUnknownUser() {
        when(quizRepository.findById(3L)).thenReturn(Optional.of(quiz()));
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertRejected(() -> service.submitQuiz(answers(Map.of())), HttpStatus.NOT_FOUND, "User not found: 1");
    }

    @Test
    void submissionPastTheTimeLimitAndGracePeriodIsRejected() {
        Quiz quiz = quiz(objective(10L, 0, 2));
        quiz.setTimeLimit(10);
        submittable(quiz);
        long startedAt = epochMillisBeforeNow(10 * 60 + 60 + 5);

        assertRejected(() -> service.submitQuiz(new QuizSubmissionRequest(1L, 3L, Map.of(10L, 0), null, startedAt)),
            HttpStatus.BAD_REQUEST, "Quiz time limit exceeded. Submission rejected.");
        verify(quizAttemptRepository, never()).save(any());
        assertNothingWasAwarded();
    }

    @Test
    void submissionWithinTheGracePeriodIsAcceptedAndKeepsTheReportedStart() {
        Quiz quiz = quiz(objective(10L, 0, 2));
        quiz.setTimeLimit(10);
        submittable(quiz);
        attemptSaveReturnsItsArgument();
        long startedAt = epochMillisBeforeNow(10 * 60 + 30);

        QuizAttempt attempt =
            service.submitQuiz(new QuizSubmissionRequest(1L, 3L, Map.of(10L, 0), null, startedAt));

        assertThat(attempt.getScore()).isEqualTo(2);
        assertThat(attempt.getStartTime())
            .isEqualTo(LocalDateTime.ofInstant(Instant.ofEpochMilli(startedAt), ZoneId.systemDefault()));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = 0)
    void quizWithoutATimeLimitAcceptsAnyDuration(Integer timeLimit) {
        Quiz quiz = quiz(objective(10L, 0, 2));
        quiz.setTimeLimit(timeLimit);
        submittable(quiz);
        attemptSaveReturnsItsArgument();
        long yesterday = epochMillisBeforeNow(24 * 60 * 60);

        assertThat(service.submitQuiz(new QuizSubmissionRequest(1L, 3L, Map.of(10L, 0), null, yesterday)).getScore())
            .isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource(value = {"null, 10, 10", "0, 10, 10", "null, null, 0"}, nullValues = "null")
    void startTimeIsEstimatedFromTheTimeLimitWhenNotReported(Long startedAt, Integer timeLimit, int minutesAgo) {
        Quiz quiz = quiz(objective(10L, 0, 2));
        quiz.setTimeLimit(timeLimit);
        submittable(quiz);
        attemptSaveReturnsItsArgument();
        LocalDateTime before = LocalDateTime.now();

        QuizAttempt attempt =
            service.submitQuiz(new QuizSubmissionRequest(1L, 3L, Map.of(10L, 0), null, startedAt));

        assertThat(attempt.getStartTime())
            .isBetween(before.minusMinutes(minutesAgo), LocalDateTime.now().minusMinutes(minutesAgo));
    }

    @Test
    void attemptHistoryReturnsEveryAttempt() {
        when(quizAttemptRepository.findByUserIdWithQuiz(1L)).thenReturn(List.of(
            QuizAttempt.builder().id(9L).build(), QuizAttempt.builder().id(8L).build()));

        assertThat(service.getAttemptsByUserId(1L)).extracting(QuizAttempt::getId).containsExactly(9L, 8L);
    }
}
