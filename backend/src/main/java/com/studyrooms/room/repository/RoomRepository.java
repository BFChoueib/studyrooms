package com.studyrooms.room.repository;

import com.studyrooms.room.entity.Room;
import com.studyrooms.room.entity.RoomType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long> {

    /**
     * Public rooms only, newest first.
     * EntityGraph loads createdBy in the same query (no N+1).
     */
    @EntityGraph(attributePaths = "createdBy")
    List<Room> findAllByTypeOrderByCreatedAtDesc(RoomType type);

    Optional<Room> findByDirectKey(String directKey);
}
