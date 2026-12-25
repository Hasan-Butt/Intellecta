package com.intellecta.intellecta_backend.repository;

import java.util.Map;
import java.time.ZoneOffset;
import java.time.ZoneId;
import com.intellecta.intellecta_backend.enums.NoteCategory;
import com.intellecta.intellecta_backend.enums.QuestionType;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.Achievement;
import com.intellecta.intellecta_backend.model.BadgeDefinition;
import com.intellecta.intellecta_backend.model.DistractionEntry;
import com.intellecta.intellecta_backend.model.Document;
import com.intellecta.intellecta_backend.model.Notes;
import com.intellecta.intellecta_backend.model.Notification;
import com.intellecta.intellecta_backend.model.Question;
import com.intellecta.intellecta_backend.model.Quiz;
import com.intellecta.intellecta_backend.model.QuizAttempt;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.model.User;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the hand-written {@code @Query} methods against the H2 database from application-test.properties.
 * That database is shared by every Spring context in the test run, so queries without a user filter are
 * asserted on this test's own rows only.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class CustomQueriesTest {

    private static final LocalDate DAY = LocalDate.of(2026, 3, 10);
    private static final LocalDateTime NOON = DAY.atTime(12, 0);

    @Autowired private TestEntityManager entityManager;
    @Autowired private DataSource dataSource;
    @Autowired private AchievementRepository achievementRepository;
    @Autowired private BadgeDefinitionRepository badgeDefinitionRepository;
    @Autowired private DistractionRepository distractionRepository;
    @Autowired private DocumentRepository documentRepository;
    @Autowired private NotesRepository notesRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private QuizAttemptRepository quizAttemptRepository;
    @Autowired private QuizRepository quizRepository;
    @Autowired private StudySessionRepository studySessionRepository;

    private User ada;
    private User bob;

    @BeforeEach
    void createUsers() {
        ada = entityManager.persist(new User("ada", "ada@example.com", "hashed", UserRoles.STUDENT));
        bob = entityManager.persist(new User("bob", "bob@example.com", "hashed", UserRoles.STUDENT));
    }

    /** Forces the queries to read database rows instead of the entities still held in memory. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private Notes note(User user, String title, String content, NoteCategory category, String tags) {
        return entityManager.persist(Notes.builder()
            .user(user).title(title).content(content).category(category).tags(tags).build());
    }

    private Document document(User user, String fileName, String subject, String tags) {
        return entityManager.persist(Document.builder()
            .user(user).fileName(fileName).fileUrl("https://cdn.example.com/file").subject(subject).tags(tags).build());
    }

    private Notification notification(Long userId, boolean read, LocalDateTime createdAt) {
        return entityManager.persist(Notification.builder()
            .title("Title").message("Message").type("SYSTEM").userId(userId).isRead(read).createdAt(createdAt).build());
    }

    private StudySession session(User user, LocalDateTime start, LocalDateTime end, int pomodoros) {
        return entityManager.persist(StudySession.builder()
            .user(user).subject("Physics").startTime(start).endTime(end).pomodorosCompleted(pomodoros).build());
    }

    private void distraction(User user, LocalDateTime loggedAt) {
        entityManager.persist(DistractionEntry.builder().user(user).reason("Phone").loggedAt(loggedAt).build());
    }

    private Quiz quizWithQuestions(int count) {
        Quiz quiz = entityManager.persist(Quiz.builder().topic("Waves").category("Physics").build());
        for (int i = 0; i < count; i++) {
            entityManager.persist(Question.builder().text("Question " + i).questionType(QuestionType.OBJECTIVE)
                .options(List.of("A", "B", "C")).correctOptionIndex(0).quiz(quiz).build());
        }
        return quiz;
    }

    private QuizAttempt attempt(User user, Quiz quiz, LocalDateTime start) {
        return entityManager.persist(QuizAttempt.builder().user(user).quiz(quiz).startTime(start).build());
    }

    @Test
    void testsRunOnTheDatabaseFromTheTestProfile() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getURL()).startsWith("jdbc:h2:mem:intellecta");
        }
    }

    @Test
    void achievementsAreCountedPerBadge() {
        entityManager.persist(Achievement.builder().user(ada).badgeName("TEST_BADGE").build());
        entityManager.persist(Achievement.builder().user(bob).badgeName("TEST_BADGE").build());
        entityManager.persist(Achievement.builder().user(ada).badgeName("TEST_OTHER").build());
        flushAndClear();

        assertThat(achievementRepository.countByBadgeName("TEST_BADGE")).isEqualTo(2);
        assertThat(achievementRepository.countByBadgeName("TEST_MISSING")).isZero();
    }

    @Test
    void badgeDefinitionsAreCountedPerRarity() {
        for (String key : List.of("test-a", "test-b")) {
            entityManager.persist(BadgeDefinition.builder()
                .badgeKey(key).displayName(key).rarity("TEST_RARITY").ruleType("TOTAL_NOTES").build());
        }
        flushAndClear();

        assertThat(badgeDefinitionRepository.countByRarity("TEST_RARITY")).isEqualTo(2);
        assertThat(badgeDefinitionRepository.countByRarity("TEST_MISSING")).isZero();
    }

    @Test
    void distractionsAreFoundFromTheGivenMoment() {
        distraction(ada, NOON.plusHours(5));
        distraction(ada, NOON);
        distraction(ada, NOON.minusSeconds(1));
        distraction(bob, NOON);
        flushAndClear();

        assertThat(distractionRepository.findByUserIdAndLoggedAtGreaterThanEqual(ada.getId(), NOON))
            .extracting(DistractionEntry::getLoggedAt).containsExactlyInAnyOrder(NOON, NOON.plusHours(5));
    }

    @Test
    void documentSearchMatchesNameOrTagIgnoringCase() {
        Document byName = document(ada, "Quantum Notes.pdf", "Physics", null);
        Document byTag = document(ada, "week1.pdf", "Chemistry", "exam,QUANTUM");
        document(ada, "essay.pdf", "History", null);
        document(bob, "quantum.pdf", "Physics", "quantum");
        flushAndClear();

        assertThat(documentRepository.searchByNameOrTag(ada.getId(), "quanTUM"))
            .extracting(Document::getId).containsExactlyInAnyOrder(byName.getId(), byTag.getId());
    }

    @Test
    void documentSearchCanBeLimitedToASubject() {
        Document physicsByName = document(ada, "quantum.pdf", "Physics", null);
        Document physicsByTag = document(ada, "week1.pdf", "Physics", "quantum");
        document(ada, "quantum chemistry.pdf", "Chemistry", "quantum");
        document(ada, "optics.pdf", "Physics", "light");
        document(bob, "quantum.pdf", "Physics", "quantum");
        flushAndClear();

        assertThat(documentRepository.searchByNameOrTagInSubject(ada.getId(), "Physics", "Quantum"))
            .extracting(Document::getId).containsExactlyInAnyOrder(physicsByName.getId(), physicsByTag.getId());
    }

    @Test
    void noteKeywordSearchCoversTitleContentTagsAndCategory() {
        Notes byTitle = note(ada, "Physics summary", null, null, null);
        Notes byContent = note(ada, "Untitled", "All about PHYSICS", null, null);
        Notes byTag = note(ada, "Week 1", null, null, "physics,exam");
        Notes byCategory = note(ada, "Week 2", null, NoteCategory.ADVANCED_PHYSICS, null);
        note(ada, "Poems", "Rhymes", NoteCategory.LITERATURE, "reading");
        note(bob, "Physics summary", null, null, null);
        flushAndClear();

        assertThat(notesRepository.searchByKeyword(ada.getId(), "Physics")).extracting(Notes::getId)
            .containsExactlyInAnyOrder(byTitle.getId(), byContent.getId(), byTag.getId(), byCategory.getId());
    }

    @Test
    void noteKeywordAndTagSearchRequiresBoth() {
        Notes byTitle = note(ada, "Physics summary", null, null, "Exam,week1");
        Notes byContent = note(ada, "Untitled", "All about physics", null, "exam");
        Notes byCategory = note(ada, "Week 2", null, NoteCategory.ADVANCED_PHYSICS, "exam");
        note(ada, "Physics without the tag", null, null, "homework");
        note(ada, "Physics without tags", null, null, null);
        note(bob, "Physics summary", null, null, "exam");
        flushAndClear();

        assertThat(notesRepository.searchByKeywordAndTag(ada.getId(), "PHYSICS", "exam")).extracting(Notes::getId)
            .containsExactlyInAnyOrder(byTitle.getId(), byContent.getId(), byCategory.getId());
    }

    @Test
    void notesAreFoundByTagIgnoringCase() {
        Notes tagged = note(ada, "Week 1", null, null, "homework,Exam");
        note(ada, "Exam in the title only", "exam", null, "homework");
        note(ada, "Untagged", null, null, null);
        note(bob, "Week 1", null, null, "exam");
        flushAndClear();

        assertThat(notesRepository.findByTag(ada.getId(), "exam"))
            .extracting(Notes::getId).containsExactly(tagged.getId());
    }

    @Test
    void notificationsAreTheUsersOwnPlusBroadcastsNewestFirst() {
        Notification own = notification(ada.getId(), false, NOON);
        Notification broadcast = notification(null, false, NOON.plusHours(1));
        Notification olderOwn = notification(ada.getId(), true, NOON.minusHours(1));
        Notification foreign = notification(bob.getId(), false, NOON);
        List<Long> created = List.of(own.getId(), broadcast.getId(), olderOwn.getId(), foreign.getId());
        flushAndClear();

        assertThat(notificationRepository.findNotificationsForUser(ada.getId()))
            .extracting(Notification::getId).filteredOn(created::contains)
            .containsExactly(broadcast.getId(), own.getId(), olderOwn.getId());
    }

    @Test
    void unreadCountCoversOwnAndBroadcastNotifications() {
        long before = notificationRepository.countUnreadForUser(ada.getId());
        notification(ada.getId(), false, NOON);
        notification(null, false, NOON);
        notification(ada.getId(), true, NOON);
        notification(null, true, NOON);
        notification(bob.getId(), false, NOON);
        flushAndClear();

        assertThat(notificationRepository.countUnreadForUser(ada.getId()) - before).isEqualTo(2);
    }

    @Test
    void attemptHistoryLoadsEachAttemptOnceWithItsQuestionsNewestFirst() {
        QuizAttempt first = attempt(ada, quizWithQuestions(3), NOON);
        QuizAttempt second = attempt(ada, quizWithQuestions(0), NOON);
        attempt(bob, quizWithQuestions(1), NOON);
        flushAndClear();

        List<QuizAttempt> attempts = quizAttemptRepository.findByUserIdWithQuiz(ada.getId());

        assertThat(attempts).extracting(QuizAttempt::getId).containsExactly(second.getId(), first.getId());
        assertThat(attempts).allMatch(a -> Hibernate.isInitialized(a.getQuiz().getQuestions()));
        assertThat(attempts.get(1).getQuiz().getQuestions()).hasSize(3);
    }

    @Test
    void attemptExistsOnlyForThatUserAndQuiz() {
        Quiz attempted = quizWithQuestions(1);
        Quiz untouched = quizWithQuestions(1);
        attempt(ada, attempted, NOON);
        flushAndClear();

        assertThat(quizAttemptRepository.existsByUserIdAndQuizId(ada.getId(), attempted.getId())).isTrue();
        assertThat(quizAttemptRepository.existsByUserIdAndQuizId(ada.getId(), untouched.getId())).isFalse();
        assertThat(quizAttemptRepository.existsByUserIdAndQuizId(bob.getId(), attempted.getId())).isFalse();
    }

    @Test
    void attemptsStartedBeforeTheCutoffAreCounted() {
        long before = quizAttemptRepository.countOlderThan(NOON);
        attempt(ada, quizWithQuestions(0), NOON.minusSeconds(1));
        attempt(bob, quizWithQuestions(0), NOON.minusYears(1));
        attempt(ada, quizWithQuestions(0), NOON);
        attempt(ada, quizWithQuestions(0), null);
        flushAndClear();

        assertThat(quizAttemptRepository.countOlderThan(NOON) - before).isEqualTo(2);
    }

    @Test
    void quizListLoadsEachQuizOnceWithItsQuestions() {
        Quiz withQuestions = quizWithQuestions(3);
        Quiz empty = quizWithQuestions(0);
        flushAndClear();

        List<Quiz> own = quizRepository.findAllWithQuestions().stream()
            .filter(q -> q.getId().equals(withQuestions.getId()) || q.getId().equals(empty.getId())).toList();

        assertThat(own).extracting(Quiz::getId).containsExactlyInAnyOrder(withQuestions.getId(), empty.getId());
        assertThat(own).allMatch(q -> Hibernate.isInitialized(q.getQuestions()));
        assertThat(own).filteredOn(q -> q.getId().equals(withQuestions.getId())).singleElement()
            .satisfies(q -> assertThat(q.getQuestions()).hasSize(3));
    }

    @Test
    void pomodorosAreSummedPerUser() {
        session(ada, NOON, NOON.plusHours(1), 2);
        session(ada, NOON, null, 3);
        session(bob, NOON, NOON.plusHours(1), 7);
        flushAndClear();

        assertThat(studySessionRepository.sumPomodorosByUserId(ada.getId())).isEqualTo(5);
    }

    @Test
    void pomodoroSumIsNullWithoutSessions() {
        flushAndClear();

        assertThat(studySessionRepository.sumPomodorosByUserId(ada.getId())).isNull();
    }

    @Test
    void completedSessionsNeedAStartAndAnEnd() {
        StudySession completed = session(ada, NOON, NOON.plusHours(1), 0);
        StudySession running = session(ada, NOON, null, 0);
        StudySession withoutStart = session(bob, null, NOON, 0);
        List<Long> created = List.of(completed.getId(), running.getId(), withoutStart.getId());
        flushAndClear();

        assertThat(studySessionRepository.findAllCompletedSessions())
            .extracting(StudySession::getId).filteredOn(created::contains).containsExactly(completed.getId());
    }

    @Test
    void completedSessionsOfAUserAreFilteredByStartTime() {
        StudySession atCutoff = session(ada, NOON, NOON.plusHours(1), 0);
        session(ada, NOON.minusSeconds(1), NOON.plusHours(1), 0);
        session(ada, NOON.plusHours(2), null, 0);
        session(bob, NOON, NOON.plusHours(1), 0);
        flushAndClear();

        assertThat(studySessionRepository.findCompletedByUserSince(ada.getId(), NOON))
            .extracting(StudySession::getId).containsExactly(atCutoff.getId());
    }

    @Test
    void focusMinutesAreTotalledPerUser() {
        session(ada, NOON, NOON.plusMinutes(30), 0);
        session(ada, NOON.plusDays(1), NOON.plusDays(1).plusMinutes(45), 0);
        session(ada, NOON, null, 0);
        session(bob, NOON, NOON.plusMinutes(10), 0);
        flushAndClear();

        List<Object[]> totals = studySessionRepository.totalFocusMinutesByUser();

        assertThat(totals).contains(new Object[]{ada.getId(), 75L}, new Object[]{bob.getId(), 10L});
    }

    @Test
    void focusMinutesAreTotalledPerDayOfTheGivenTimeZone() {
        ZoneId karachi = ZoneId.of("Asia/Karachi");
        LocalDateTime midnight = LocalDateTime.of(2026, 3, 9, 19, 0); // 00:00 on the 10th in Karachi
        session(ada, midnight.minusMinutes(1), midnight.plusMinutes(49), 0);
        session(ada, midnight, midnight.plusMinutes(30), 0);
        session(ada, midnight.plusHours(23), midnight.plusHours(23).plusMinutes(15), 0);
        session(ada, midnight.plusHours(24), midnight.plusHours(24).plusMinutes(20), 0);
        session(ada, midnight, null, 0);
        session(bob, midnight, midnight.plusMinutes(10), 0);
        flushAndClear();

        assertThat(studySessionRepository.dailyFocusMinutes(ada.getId(), DAY, karachi))
            .containsExactlyInAnyOrderEntriesOf(Map.of(DAY, 45L, DAY.plusDays(1), 20L));
        assertThat(studySessionRepository.dailyFocusMinutes(ada.getId(), DAY.minusDays(1), ZoneOffset.UTC))
            .containsExactlyInAnyOrderEntriesOf(Map.of(DAY.minusDays(1), 80L, DAY, 35L));
    }

    @Test
    void sessionsWithTheOldColumnsAreReadInTheTimeZoneOfTheirUser() {
        ada.setTimeZone("Asia/Karachi");
        StudySession older = entityManager.persist(StudySession.builder().user(ada).subject("Physics")
            .legacyStartTime(NOON).legacyEndTime(NOON.plusMinutes(25)).build());
        StudySession newer = session(ada, NOON.minusHours(4), NOON.minusHours(3), 0);
        flushAndClear();

        assertThat(studySessionRepository.findByUserIdOrderByStartTimeDesc(ada.getId()))
            .extracting(StudySession::getId, StudySession::getStartTime, StudySession::getDurationMinutes)
            .containsExactly(tuple(newer.getId(), NOON.minusHours(4), 60L), tuple(older.getId(), NOON.minusHours(5), 25L));
    }

    @Test
    void newSessionsLeaveTheOldColumnsEmpty() {
        Long id = session(ada, NOON, NOON.plusMinutes(30), 0).getId();
        flushAndClear();

        assertThat(entityManager.getEntityManager().createNativeQuery(
                "SELECT start_time, end_time, started_at FROM study_sessions WHERE id = " + id).getSingleResult())
            .isEqualTo(new Object[]{null, null, NOON});
    }
}
