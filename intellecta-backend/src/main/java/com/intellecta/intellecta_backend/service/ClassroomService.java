package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.util.TimeZones;
import com.intellecta.intellecta_backend.config.ClassroomProperties;
import com.intellecta.intellecta_backend.dto.response.ClassroomStatusResponse;
import com.intellecta.intellecta_backend.dto.response.ClassroomSyncResponse;
import com.intellecta.intellecta_backend.enums.ClassroomConnectionStatus;
import com.intellecta.intellecta_backend.exception.ClassroomException;
import com.intellecta.intellecta_backend.model.ClassroomConnection;
import com.intellecta.intellecta_backend.repository.*;
import com.intellecta.intellecta_backend.service.ClassroomImporter.FetchedCourse;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient.GoogleCourse;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient.Tokens;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;

/**
 * Connects a student to Google Classroom and imports from it. Calls to Google happen
 * outside database transactions, so a slow answer does not keep rows locked.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClassroomService {

    private final ClassroomProperties properties;
    private final ClassroomOAuthState oauthState;
    private final ClassroomTokenCipher cipher;
    private final GoogleClassroomClient google;
    private final ClassroomImporter importer;
    private final ClassroomConnectionRepository connectionRepository;
    private final ClassroomCourseLinkRepository courseLinkRepository;
    private final ClassroomDeadlineLinkRepository deadlineLinkRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate transaction;

    public ClassroomStatusResponse status(Long userId) {
        return connectionRepository.findByUserId(userId)
            .map(c -> new ClassroomStatusResponse(properties.isConfigured(), c.getStatus(), c.getLastSyncedAt()))
            .orElseGet(() -> new ClassroomStatusResponse(
                properties.isConfigured(), ClassroomConnectionStatus.NOT_CONNECTED, null));
    }

    /** @return the Google consent page to send the browser to */
    public String startConnecting(Long userId) {
        requireConfigured();
        return google.consentUrl(oauthState.issue(userId));
    }

    public ClassroomStatusResponse finishConnecting(Long userId, String code, String state) {
        requireConfigured();
        if (!oauthState.isValid(state, userId)) {
            throw ClassroomException.connectFailed("This connection request has expired. Please try connecting again.");
        }
        Tokens tokens = google.exchangeCode(code);
        if (!tokens.hasAllScopes()) {
            google.revoke(tokens.accessToken());
            throw ClassroomException.connectFailed(
                "Intellecta needs both permissions, to see your classes and your coursework. Please try again and tick both.");
        }
        if (tokens.refreshToken() == null) {
            throw ClassroomException.connectFailed("Google did not grant ongoing access. Please try connecting again.");
        }

        String encrypted = cipher.encrypt(tokens.refreshToken(), userId);
        transaction.executeWithoutResult(tx -> {
            ClassroomConnection connection = connectionRepository.findByUserId(userId)
                .orElseGet(() -> ClassroomConnection.builder().user(userRepository.getReferenceById(userId)).build());
            connection.setEncryptedRefreshToken(encrypted);
            connection.setStatus(ClassroomConnectionStatus.CONNECTED);
            connectionRepository.save(connection);
        });
        return status(userId);
    }

    public ClassroomSyncResponse sync(Long userId, String timeZone) {
        requireConfigured();
        ClassroomConnection connection = connectionRepository.findByUserId(userId)
            .orElseThrow(ClassroomException::notConnected);
        List<FetchedCourse> fetched;
        try {
            fetched = fetchAll(google.refreshAccessToken(decryptToken(connection, userId)));
        } catch (ClassroomException e) {
            if (e.getCode().equals(ClassroomException.needsReconnect().getCode())) {
                connectionRepository.markNeedsReconnect(userId, connection.getEncryptedRefreshToken());
            }
            throw e;
        }
        return importer.importAll(userId, fetched, TimeZones.orUtc(timeZone));
    }

    /** Forgets the token and the links. Imported courses and deadlines stay with the student. */
    public void disconnect(Long userId) {
        connectionRepository.findByUserId(userId).ifPresent(connection -> {
            if (properties.isConfigured()) {
                try {
                    google.revoke(cipher.decrypt(connection.getEncryptedRefreshToken(), userId));
                } catch (GeneralSecurityException e) {
                    log.warn("Could not decrypt a Classroom token to revoke it; deleting it anyway");
                }
            }
            transaction.executeWithoutResult(tx -> {
                courseLinkRepository.deleteByUserId(userId);
                deadlineLinkRepository.deleteByUserId(userId);
                connectionRepository.deleteById(connection.getId());
            });
        });
    }

    private List<FetchedCourse> fetchAll(String accessToken) {
        List<FetchedCourse> fetched = new ArrayList<>();
        for (GoogleCourse course : google.listActiveCourses(accessToken)) {
            try {
                fetched.add(new FetchedCourse(course, google.listCourseWork(accessToken, course.id())));
            } catch (ClassroomException e) {
                // One restricted course should not stop the others from being imported.
                if (!e.getCode().equals(ClassroomException.googleRefused().getCode())) throw e;
                fetched.add(new FetchedCourse(course, null));
            }
        }
        return fetched;
    }

    private String decryptToken(ClassroomConnection connection, Long userId) {
        try {
            return cipher.decrypt(connection.getEncryptedRefreshToken(), userId);
        } catch (GeneralSecurityException e) {
            log.warn("Could not decrypt a stored Classroom token. Was the encryption key changed?");
            throw ClassroomException.needsReconnect();
        }
    }

    private void requireConfigured() {
        if (!properties.isConfigured()) throw ClassroomException.notConfigured();
    }
}
