package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The upstream call is answered by {@link MockRestServiceServer}, so nothing reaches the network. */
class UploadThingPresignControllerTest extends ControllerTestSupport {

    private static final String UPSTREAM = "https://api.uploadthing.com/v7/prepareUpload";
    private static final String ONE_FILE = """
        {"files":[{"name":"notes.pdf","size":2048,"type":"application/pdf"}]}""";

    private final UploadThingPresignController controller = new UploadThingPresignController();
    private MockRestServiceServer upstream;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(controller, "restTemplate");
        upstream = MockRestServiceServer.createServer(restTemplate);
        mvc = mvcFor(controller);
        configureToken(encodedToken());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void missingTokenIsReportedAsAServerProblem(String token) throws Exception {
        configureToken(token);

        presign(ONE_FILE)
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.error").value("UPLOADTHING_TOKEN is not configured on the server"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"files\":[]}", "{\"files\":\"notes.pdf\"}"})
    void requestWithoutFilesIsRejected(String body) throws Exception {
        presign(body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("Request body must include a non-empty 'files' array"));
    }

    @Test
    void fileDetailsAreForwardedAndTheResponseIsReshaped() throws Exception {
        upstream.expect(requestTo(UPSTREAM))
            .andExpect(MockRestRequestMatchers.method(HttpMethod.POST))
            .andExpect(MockRestRequestMatchers.header("x-uploadthing-api-key", "test-api-key"))
            .andExpect(MockRestRequestMatchers.content().json("""
                {"fileName":"notes.pdf","fileSize":2048,"fileType":"application/pdf"}"""))
            .andRespond(withSuccess("{\"url\":\"https://ingest.example.com/put\",\"key\":\"abc\"}",
                MediaType.APPLICATION_JSON));

        presign(ONE_FILE)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.presignedUrl").value("https://ingest.example.com/put"))
            .andExpect(jsonPath("$.key").value("abc"))
            .andExpect(jsonPath("$.fileUrl").value("https://test-app.ufs.sh/f/abc"));
        upstream.verify();
    }

    @Test
    void undecodableTokenIsUsedAsTheRawApiKey() throws Exception {
        configureToken("raw!key");
        upstream.expect(requestTo(UPSTREAM))
            .andExpect(MockRestRequestMatchers.header("x-uploadthing-api-key", "raw!key"))
            .andRespond(withSuccess("{\"url\":\"https://ingest.example.com/put\",\"key\":\"abc\"}",
                MediaType.APPLICATION_JSON));

        presign(ONE_FILE)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.presignedUrl").value("https://ingest.example.com/put"));
        upstream.verify();
    }

    @Test
    void unexpectedUpstreamBodyIsPassedThrough() throws Exception {
        upstream.expect(requestTo(UPSTREAM))
            .andRespond(withSuccess("{\"reason\":\"no url\"}", MediaType.APPLICATION_JSON));

        presign(ONE_FILE)
            .andExpect(status().isOk())
            .andExpect(content().string("{\"reason\":\"no url\"}"));
    }

    @Test
    void upstreamErrorStatusAndBodyArePassedThrough() throws Exception {
        upstream.expect(requestTo(UPSTREAM))
            .andRespond(withStatus(HttpStatus.FORBIDDEN).body("{\"error\":\"Invalid API key\"}"));

        presign(ONE_FILE)
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("Invalid API key"));
    }

    @Test
    void unreadableUpstreamResponseIsAServerError() throws Exception {
        upstream.expect(requestTo(UPSTREAM)).andRespond(withSuccess("<html>", MediaType.TEXT_HTML));

        presign(ONE_FILE)
            .andExpect(status().isInternalServerError())
            .andExpect(content().string(startsWith("{\"error\":")));
    }

    private ResultActions presign(String body) throws Exception {
        return mvc.perform(post("/api/uploadthing/presign").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void configureToken(String token) {
        ReflectionTestUtils.setField(controller, "uploadThingToken", token);
    }

    private static String encodedToken() {
        return Base64.getEncoder().encodeToString(
            "{\"apiKey\":\"test-api-key\",\"appId\":\"test-app\"}".getBytes(StandardCharsets.UTF_8));
    }
}
