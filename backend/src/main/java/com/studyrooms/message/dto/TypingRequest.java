package com.studyrooms.message.dto;

/** Client tells the room whether it is currently typing. */
public record TypingRequest(boolean typing) {
}
