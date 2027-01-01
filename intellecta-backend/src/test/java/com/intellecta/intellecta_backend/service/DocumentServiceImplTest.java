package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.DocumentTagRequest;
import com.intellecta.intellecta_backend.dto.response.DocumentResponse;
import com.intellecta.intellecta_backend.model.Document;
import com.intellecta.intellecta_backend.repository.DocumentRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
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

import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentServiceImplTest {

    private static final String URL = "https://utfs.io/f/abc";

    @Mock private DocumentRepository documentRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private DocumentServiceImpl service;

    private Document documentOwnedBy(long userId, String tags) {
        return Document.builder().id(4L).fileName("notes.pdf").fileUrl(URL).subject("Physics")
            .tags(tags).user(student(userId)).build();
    }

    private DocumentTagRequest tags(List<String> tags) {
        DocumentTagRequest request = new DocumentTagRequest();
        request.setTags(tags);
        return request;
    }

    private void userExistsAndSaveWorks() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student(1L)));
        when(documentRepository.save(any(Document.class))).then(returnsFirstArg());
    }

    @Test
    void registerStoresTheUploadedFilesDetails() {
        userExistsAndSaveWorks();

        DocumentResponse response =
            service.registerDocument(1L, URL, "notes.pdf", "slides", 2048L, "Physics", "Semester 3");

        assertThat(response.getFileUrl()).isEqualTo(URL);
        assertThat(response.getFileName()).isEqualTo("notes.pdf");
        assertThat(response.getFileType()).isEqualTo("slides");
        assertThat(response.getFileSize()).isEqualTo(2048L);
        assertThat(response.getSubject()).isEqualTo("Physics");
        assertThat(response.getSemester()).isEqualTo("Semester 3");
        assertThat(response.getTags()).isEmpty();
        ArgumentCaptor<Document> saved = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository).save(saved.capture());
        assertThat(saved.getValue().getUser().getId()).isEqualTo(1L);
    }

    @Test
    void registerFillsInMissingDetails() {
        userExistsAndSaveWorks();

        DocumentResponse response = service.registerDocument(1L, URL, "notes.pdf", null, null, null, null);

        assertThat(response.getSubject()).isEqualTo("General");
        assertThat(response.getSemester()).isEqualTo("Semester 1");
        assertThat(response.getFileSize()).isZero();
    }

    @ParameterizedTest
    @CsvSource({"Notes.PDF,pdf", "a.doc,doc", "a.docx,doc", "a.png,image", "a.jpg,image", "a.JPEG,image", "a.zip,file"})
    void registerGuessesTheFileTypeFromTheName(String fileName, String expected) {
        userExistsAndSaveWorks();

        assertThat(service.registerDocument(1L, URL, fileName, null, 1L, "Physics", "Semester 1").getFileType())
            .isEqualTo(expected);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void registerRequiresAFileUrlAndName(String missing) {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student(1L)));

        assertThatThrownBy(() -> service.registerDocument(1L, missing, "a.pdf", null, 1L, null, null))
            .hasMessage("fileUrl is required");
        assertThatThrownBy(() -> service.registerDocument(1L, URL, missing, null, 1L, null, null))
            .hasMessage("fileName is required");
        verify(documentRepository, never()).save(any());
    }

    @Test
    void registerFailsForUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registerDocument(1L, URL, "a.pdf", null, 1L, null, null))
            .hasMessage("User not found");
    }

    @Test
    void listSplitsStoredTags() {
        when(documentRepository.findByUserIdOrderByUploadDateDesc(1L))
            .thenReturn(List.of(documentOwnedBy(1L, "exam,week 3"), documentOwnedBy(1L, null)));

        assertThat(service.getAllDocuments(1L)).extracting(DocumentResponse::getTags)
            .containsExactly(List.of("exam", "week 3"), List.of());
    }

    @Test
    void listBySubjectOnlyAsksForThatSubject() {
        when(documentRepository.findByUserIdAndSubjectOrderByUploadDateDesc(1L, "Physics"))
            .thenReturn(List.of(documentOwnedBy(1L, "")));

        assertThat(service.getDocumentsBySubject(1L, "Physics")).singleElement()
            .satisfies(d -> assertThat(d.getSubject()).isEqualTo("Physics"));
    }

    @Test
    void tagReplacesTheExistingTags() {
        Document document = documentOwnedBy(1L, "old");
        when(documentRepository.findById(4L)).thenReturn(Optional.of(document));
        when(documentRepository.save(document)).thenReturn(document);

        assertThat(service.tagDocument(1L, 4L, tags(List.of("exam", "week 3"))).getTags())
            .containsExactly("exam", "week 3");
        assertThat(service.tagDocument(1L, 4L, tags(null)).getTags()).isEmpty();
    }

    @Test
    void tagRefusesAnotherUsersDocument() {
        when(documentRepository.findById(4L)).thenReturn(Optional.of(documentOwnedBy(2L, "")));

        assertThatThrownBy(() -> service.tagDocument(1L, 4L, tags(List.of("x")))).hasMessage("Access denied");
        verify(documentRepository, never()).save(any());
    }

    @Test
    void tagFailsForUnknownDocument() {
        when(documentRepository.findById(4L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.tagDocument(1L, 4L, tags(List.of()))).hasMessage("Document not found");
    }

    @Test
    void searchIsLimitedToTheSubjectWhenOneIsGiven() {
        when(documentRepository.searchByNameOrTagInSubject(1L, "Physics", "note"))
            .thenReturn(List.of(documentOwnedBy(1L, "")));

        assertThat(service.searchDocuments(1L, "note", "Physics")).hasSize(1);
        verify(documentRepository, never()).searchByNameOrTag(any(), any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = " ")
    void searchCoversEverythingWithoutASubject(String subject) {
        when(documentRepository.searchByNameOrTag(1L, "note")).thenReturn(List.of(documentOwnedBy(1L, "")));

        assertThat(service.searchDocuments(1L, "note", subject)).hasSize(1);
    }

    @Test
    void deleteRemovesTheUsersOwnDocument() {
        Document document = documentOwnedBy(1L, "");
        when(documentRepository.findById(4L)).thenReturn(Optional.of(document));

        service.deleteDocument(1L, 4L);

        verify(documentRepository).delete(document);
    }

    @Test
    void deleteRefusesAnotherUsersDocument() {
        when(documentRepository.findById(4L)).thenReturn(Optional.of(documentOwnedBy(2L, "")));

        assertThatThrownBy(() -> service.deleteDocument(1L, 4L)).hasMessage("Access denied");
        verify(documentRepository, never()).delete(any());
    }

    @Test
    void deleteFailsForUnknownDocument() {
        when(documentRepository.findById(4L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteDocument(1L, 4L)).hasMessage("Document not found");
    }
}
