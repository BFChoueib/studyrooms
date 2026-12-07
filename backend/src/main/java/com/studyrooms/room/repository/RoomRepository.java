package com.studyrooms.room.repository;

import com.studyrooms.room.entity.Room;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoomRepository extends JpaRepository<Room, Long> {

    /** Newest rooms first for the "all rooms" screen. */
    List<Room> findAllByOrderByCreatedAtDesc();
}
