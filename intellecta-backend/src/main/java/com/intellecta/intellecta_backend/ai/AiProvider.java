package com.intellecta.intellecta_backend.ai;

/**
 * One AI service. To switch to another, add an implementation and set AI_PROVIDER to its id;
 * nothing outside this package knows which one is in use.
 */
public interface AiProvider {

    String id();

    /** @throws AiException when there is no usable answer */
    <T> T generate(AiRequest<T> request);
}
