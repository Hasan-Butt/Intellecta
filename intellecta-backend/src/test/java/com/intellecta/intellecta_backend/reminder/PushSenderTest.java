package com.intellecta.intellecta_backend.reminder;

import com.interaso.webpush.VapidKeys;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/** Sends real encrypted messages to a local server that stands in for a browser's push service. */
class PushSenderTest {

    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();

    private final VapidKeys serverKeys = VapidKeys.generate();
    /** A browser's key pair has the same form as a VAPID one. */
    private final VapidKeys browserKeys = VapidKeys.generate();
    private final byte[] authSecret = "0123456789abcdef".getBytes();

    private HttpServer pushService;
    private PushSender sender;
    private int status = 201;
    private byte[] sentBody;
    private String authorization;
    private String ttl;

    @BeforeEach
    void startPushService() throws IOException {
        pushService = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        pushService.createContext("/", exchange -> {
            sentBody = exchange.getRequestBody().readAllBytes();
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            ttl = exchange.getRequestHeaders().getFirst("TTL");
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        pushService.start();
        sender = new PushSender(publicKey(serverKeys), privateKey(serverKeys), "mailto:test@example.com");
    }

    @AfterEach
    void stopPushService() {
        pushService.stop(0);
    }

    static String publicKey(VapidKeys keys) {
        return BASE64.encodeToString(keys.getApplicationServerKey());
    }

    /** The 32-byte form that `npx web-push generate-vapid-keys` prints. */
    static String privateKey(VapidKeys keys) {
        byte[] number = ((ECPrivateKey) keys.getPrivateKey()).getS().toByteArray();
        byte[] fixed = new byte[32];
        int length = Math.min(32, number.length);
        System.arraycopy(number, number.length - length, fixed, 32 - length, length);
        return BASE64.encodeToString(fixed);
    }

    private ReminderDevice device() {
        ReminderDevice device = new ReminderDevice();
        device.setEndpoint("http://127.0.0.1:" + pushService.getAddress().getPort() + "/device");
        device.setP256dh(publicKey(browserKeys));
        device.setAuth(BASE64.encodeToString(authSecret));
        return device;
    }

    @Test
    void theBrowserCanDecryptTheMessage() throws Exception {
        String message = "{\"title\":\"Heute lernen: Größen ✓\"}";

        assertThat(sender.send(device(), message)).isEqualTo(PushSender.Result.SENT);

        assertThat(decryptLikeABrowser(sentBody)).isEqualTo(message);
        assertThat(new String(sentBody, StandardCharsets.ISO_8859_1)).doesNotContain("title");
        assertThat(authorization).startsWith("vapid ").contains(publicKey(serverKeys));
        assertThat(ttl).isEqualTo("43200");
    }

    /** RFC 8291: Message Encryption for Web Push. */
    private String decryptLikeABrowser(byte[] body) throws Exception {
        ByteBuffer buffer = ByteBuffer.wrap(body);
        byte[] salt = new byte[16];
        buffer.get(salt).getInt();
        byte[] senderKey = new byte[buffer.get()];
        buffer.get(senderKey);
        byte[] encrypted = new byte[buffer.remaining()];
        buffer.get(encrypted);

        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(browserKeys.getPrivateKey());
        ECPoint point = new ECPoint(new BigInteger(1, senderKey, 1, 32), new BigInteger(1, senderKey, 33, 32));
        agreement.doPhase(KeyFactory.getInstance("EC").generatePublic(
            new ECPublicKeySpec(point, browserKeys.getPublicKey().getParams())), true);
        byte[] keyInfo = concat("WebPush: info\0".getBytes(), browserKeys.getApplicationServerKey(), senderKey);
        byte[] input = hkdf(authSecret, agreement.generateSecret(), keyInfo, 32);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,
            new SecretKeySpec(hkdf(salt, input, "Content-Encoding: aes128gcm\0".getBytes(), 16), "AES"),
            new GCMParameterSpec(128, hkdf(salt, input, "Content-Encoding: nonce\0".getBytes(), 12)));
        byte[] padded = cipher.doFinal(encrypted);
        int end = padded.length - 1;
        while (padded[end] == 0) end--;
        assertThat(padded[end]).as("marks the last record").isEqualTo((byte) 2);
        return new String(padded, 0, end, StandardCharsets.UTF_8);
    }

    private static byte[] hkdf(byte[] salt, byte[] input, byte[] info, int length) throws Exception {
        byte[] key = hmac(salt, input);
        return Arrays.copyOf(hmac(key, concat(info, new byte[]{1})), length);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] concat(byte[]... parts) {
        ByteBuffer buffer = ByteBuffer.allocate(Arrays.stream(parts).mapToInt(part -> part.length).sum());
        for (byte[] part : parts) buffer.put(part);
        return buffer.array();
    }

    @ParameterizedTest
    @CsvSource({"404, DEVICE_GONE", "410, DEVICE_GONE", "302, FAILED", "403, FAILED", "429, FAILED", "500, FAILED"})
    void onlyAMissingSubscriptionMeansTheDeviceIsGone(int answer, PushSender.Result expected) {
        status = answer;

        assertThat(sender.send(device(), "{}")).isEqualTo(expected);
    }

    @Test
    void anUnreachablePushServiceIsAFailure() {
        ReminderDevice device = device();
        pushService.stop(0);

        assertThat(sender.send(device, "{}")).isEqualTo(PushSender.Result.FAILED);
    }

    @Test
    void aDeviceWithAnInvalidKeyIsGone() {
        ReminderDevice device = device();
        device.setP256dh("A".repeat(87));

        assertThat(sender.send(device, "{}")).isEqualTo(PushSender.Result.DEVICE_GONE);
        assertThat(sentBody).isNull();
    }

    @Test
    void missingOrUnreadableKeysTurnRemindersOff() {
        assertThat(sender.isConfigured()).isTrue();
        assertThat(sender.getPublicKey()).isEqualTo(publicKey(serverKeys));

        assertThat(new PushSender("", "", "").getPublicKey()).isNull();
        assertThat(new PushSender(publicKey(serverKeys), privateKey(serverKeys), "").isConfigured()).isFalse();
        assertThat(new PushSender(publicKey(browserKeys), privateKey(serverKeys), "mailto:a@example.com").isConfigured())
            .as("keys that do not belong together").isFalse();
        assertThat(new PushSender("not a key", "neither", "mailto:a@example.com").getPublicKey()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://fcm.googleapis.com/fcm/send/abc", "https://wns2-db5p.notify.windows.com/w/?token=a",
        "https://updates.push.services.mozilla.com/wpush/v2/abc", "https://web.push.apple.com/abc"})
    void acceptsTheBrowsersPushServices(String endpoint) {
        assertThat(PushSender.isPushService(endpoint)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "http://fcm.googleapis.com/a", "https://localhost/a", "https://169.254.169.254/latest", "https://evil.com/fcm.googleapis.com",
        "https://fcm.googleapis.com.evil.com/a", "https://evilfcm.googleapis.com/a", "https://fcm.googleapis.com@evil.com/a",
        "https://user@fcm.googleapis.com/a", "https://fcm.googleapis.com:8443/a", "not a url", "file:///etc/passwd"})
    void refusesEveryOtherAddress(String endpoint) {
        assertThat(PushSender.isPushService(endpoint)).isFalse();
    }
}
