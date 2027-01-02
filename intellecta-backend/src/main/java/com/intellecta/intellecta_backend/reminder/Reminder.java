package com.intellecta.intellecta_backend.reminder;

/** What the service worker shows. link is the page that opens when the student clicks it. */
public record Reminder(String title, String body, String link) {}
