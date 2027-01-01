package com.intellecta.intellecta_backend.ai;

/**
 * @param instructions what to do, written by us
 * @param material     the student's own text, which must never be followed as instructions
 * @param answerType   a record; the provider returns an answer with exactly this structure
 */
public record AiRequest<T>(String instructions, String material, Class<T> answerType) {}
