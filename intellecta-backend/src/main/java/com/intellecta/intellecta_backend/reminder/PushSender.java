package com.intellecta.intellecta_backend.reminder;

import com.interaso.webpush.VapidKeys;
import com.interaso.webpush.WebPush;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

/** Sends encrypted messages through the browsers' push services. Without valid VAPID keys it stays off. */
@Slf4j
@Component
public class PushSender {

    public enum Result { SENT, DEVICE_GONE, FAILED }

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    /** A reminder about today is useless tomorrow, so an offline device gets it within this time or never. */
    private static final int KEEP_FOR_SECONDS = 12 * 60 * 60;
    /** Chrome, Edge, Firefox and Safari. The browser sends us the address, so we must not call just any host. */
    private static final List<String> PUSH_HOSTS = List.of(
        "fcm.googleapis.com", ".notify.windows.com", ".push.services.mozilla.com", ".push.apple.com");

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final String publicKey;
    private final WebPush webPush;

    public PushSender(@Value("${push.vapid.public-key:}") String publicKey,
                      @Value("${push.vapid.private-key:}") String privateKey,
                      @Value("${push.vapid.subject:}") String subject) {
        this.publicKey = publicKey;
        this.webPush = publicKey.isBlank() || privateKey.isBlank() || subject.isBlank()
            ? null : create(publicKey, privateKey, subject);
    }

    private static WebPush create(String publicKey, String privateKey, String subject) {
        try {
            return new WebPush(subject, VapidKeys.fromUncompressedBytes(publicKey, privateKey));
        } catch (Exception e) {
            // Without the exception: its message could contain the private key.
            log.error("Reminders are off because the VAPID keys cannot be read. See docs/reminders-setup.md.");
            return null;
        }
    }

    public boolean isConfigured() {
        return webPush != null;
    }

    /** Browsers need it to subscribe. It is not secret. */
    public String getPublicKey() {
        return isConfigured() ? publicKey : null;
    }

    static boolean isPushService(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getPort() == -1 && uri.getUserInfo() == null
                && PUSH_HOSTS.stream().anyMatch(known -> known.startsWith(".") ? host.endsWith(known) : host.equals(known));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    Result send(ReminderDevice device, String payload) {
        HttpRequest request;
        try {
            byte[] body = webPush.getBody(payload.getBytes(StandardCharsets.UTF_8),
                Base64.getUrlDecoder().decode(device.getP256dh()), Base64.getUrlDecoder().decode(device.getAuth()));
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(device.getEndpoint())).timeout(TIMEOUT)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
            webPush.getHeaders(device.getEndpoint(), KEEP_FOR_SECONDS, null, null).forEach(builder::header);
            request = builder.build();
        } catch (Exception e) {
            log.warn("Reminder device {} has unusable keys", device.getId());
            return Result.DEVICE_GONE;
        }
        try {
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status >= 200 && status < 300) return Result.SENT;
            if (status == 404 || status == 410) return Result.DEVICE_GONE;
            log.warn("The push service answered {} for reminder device {}", status, device.getId());
        } catch (IOException e) {
            log.warn("Could not reach the push service for reminder device {}: {}", device.getId(), e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return Result.FAILED;
    }
}
