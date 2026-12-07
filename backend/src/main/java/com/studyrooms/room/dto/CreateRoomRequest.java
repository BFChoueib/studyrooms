package com.studyrooms.room.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /api/rooms. */
public record CreateRoomRequest(

        @NotBlank(message = "Room name is required")
        @Size(min = 3, max = 100, message = "Room name must be between 3 and 100 characters")
        String name,

        @Size(max = 500, message = "Description must be at most 500 characters")
        String description
) {
}
