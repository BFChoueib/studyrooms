package com.studyrooms.room.repository;

import com.studyrooms.room.entity.Room;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoomRepository extends JpaRepository<Room, Long> {

    /**
     * Newest rooms first for the "all rooms" screen.
     * EntityGraph loads createdBy in the same query (no N+1).
     */
    @EntityGraph(attributePaths = "createdBy")
    List<Room> findAllByOrderByCreatedAtDesc();
}
