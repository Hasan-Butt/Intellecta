package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.response.AdaptiveCategoryDto;
import com.intellecta.intellecta_backend.model.Quiz;
import com.intellecta.intellecta_backend.model.QuizAttempt;
import com.intellecta.intellecta_backend.model.SubjectCategory;
import com.intellecta.intellecta_backend.model.SubjectTopic;
import com.intellecta.intellecta_backend.repository.QuizAttemptRepository;
import com.intellecta.intellecta_backend.repository.QuizRepository;
import com.intellecta.intellecta_backend.repository.SubjectCategoryRepository;
import com.intellecta.intellecta_backend.repository.SubjectTopicRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContentRepositoryServiceTest {

    @Mock private SubjectCategoryRepository categoryRepository;
    @Mock private SubjectTopicRepository topicRepository;
    @Mock private QuizRepository quizRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @InjectMocks private ContentRepositoryService service;

    private SubjectCategory category(String name) {
        return SubjectCategory.builder().id(2L).name(name).build();
    }

    private List<QuizAttempt> attempts(String category, int failed, int passed) {
        List<QuizAttempt> attempts = new ArrayList<>();
        for (int i = 0; i < failed + passed; i++) {
            attempts.add(QuizAttempt.builder().quiz(Quiz.builder().category(category).build())
                .score(i < failed ? 4 : 5).totalQuestions(10).build());
        }
        return attempts;
    }

    @Test
    void categoriesCarryTheirQuizCount() {
        when(categoryRepository.findAll()).thenReturn(List.of(category("OOP"), category("Calculus")));
        when(quizRepository.countByCategory("OOP")).thenReturn(4L);
        when(quizRepository.countByCategory("Calculus")).thenReturn(0L);

        assertThat(service.getAllCategories()).extracting(SubjectCategory::getName, SubjectCategory::getQuizCount)
            .containsExactly(tuple("OOP", 4L), tuple("Calculus", 0L));
    }

    @Test
    void adaptiveStatsRankCategoriesByFailureRate() {
        List<QuizAttempt> all = new ArrayList<>(attempts("OOP", 1, 2));
        all.addAll(attempts("Calculus", 3, 1));
        when(quizAttemptRepository.findAll()).thenReturn(all);

        assertThat(service.getAdaptiveStats())
            .extracting(AdaptiveCategoryDto::getCategoryName, AdaptiveCategoryDto::getFailureRate,
                AdaptiveCategoryDto::getTotalAttempts, AdaptiveCategoryDto::getFailureCount)
            .containsExactly(tuple("Calculus", 75.0, 4L, 3L), tuple("OOP", 33.3, 3L, 1L));
    }

    @Test
    void adaptiveStatsKeepOnlyTheFiveWorstCategories() {
        List<QuizAttempt> all = new ArrayList<>();
        for (int failed = 0; failed <= 5; failed++) {
            all.addAll(attempts("Category " + failed, failed, 5 - failed));
        }
        when(quizAttemptRepository.findAll()).thenReturn(all);

        assertThat(service.getAdaptiveStats()).extracting(AdaptiveCategoryDto::getCategoryName)
            .containsExactly("Category 5", "Category 4", "Category 3", "Category 2", "Category 1");
    }

    @Test
    void adaptiveStatsIgnoreAttemptsWithoutACategory() {
        List<QuizAttempt> all = new ArrayList<>(attempts(null, 2, 0));
        all.add(QuizAttempt.builder().score(0).totalQuestions(5).build());
        when(quizAttemptRepository.findAll()).thenReturn(all);

        assertThat(service.getAdaptiveStats()).isEmpty();
    }

    @Test
    void createSavesTheCategory() {
        SubjectCategory category = category("OOP");
        when(categoryRepository.save(category)).thenReturn(category);

        assertThat(service.createCategory(category)).isSameAs(category);
    }

    @Test
    void addTopicLinksItToTheCategory() {
        SubjectCategory category = category("OOP");
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(category));
        when(topicRepository.save(any(SubjectTopic.class))).then(returnsFirstArg());

        SubjectTopic topic = service.addTopicToCategory(2L, "Inheritance");

        assertThat(topic.getName()).isEqualTo("Inheritance");
        assertThat(topic.getCategory()).isSameAs(category);
    }

    @Test
    void addTopicFailsForUnknownCategory() {
        when(categoryRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addTopicToCategory(2L, "Inheritance")).hasMessage("Category not found");
        verify(topicRepository, never()).save(any());
    }

    @Test
    void topicsAreListedPerCategory() {
        SubjectTopic topic = SubjectTopic.builder().name("Inheritance").build();
        when(topicRepository.findByCategoryId(2L)).thenReturn(List.of(topic));

        assertThat(service.getTopicsByCategory(2L)).containsExactly(topic);
    }

    @Test
    void updateReplacesTheEditableFields() {
        SubjectCategory existing = category("OOP");
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(categoryRepository.save(existing)).thenReturn(existing);

        service.updateCategory(2L, SubjectCategory.builder().id(77L).name("Algorithms").description("Sorting")
            .code("CS201").iconName("Brain").bgColor("bg-blue-50").build());

        assertThat(existing.getId()).isEqualTo(2L);
        assertThat(existing)
            .extracting(SubjectCategory::getName, SubjectCategory::getDescription, SubjectCategory::getCode,
                SubjectCategory::getIconName, SubjectCategory::getBgColor)
            .containsExactly("Algorithms", "Sorting", "CS201", "Brain", "bg-blue-50");
    }

    @Test
    void updateFailsForUnknownCategory() {
        when(categoryRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateCategory(2L, category("OOP"))).hasMessage("Category not found");
    }

    @Test
    void deletesGoToTheMatchingRepository() {
        service.deleteCategory(2L);
        service.deleteTopic(8L);

        verify(categoryRepository).deleteById(2L);
        verify(topicRepository).deleteById(8L);
    }
}
