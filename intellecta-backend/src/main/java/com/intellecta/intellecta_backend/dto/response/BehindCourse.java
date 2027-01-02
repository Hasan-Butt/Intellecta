package com.intellecta.intellecta_backend.dto.response;

/** A course the student studied less than their plan said. */
public record BehindCourse(String courseName, double missedHours) {}
