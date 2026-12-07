package com.studyrooms.message.repository;

import com.studyrooms.message.entity.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageRepository extends JpaRepository<Message, Long> {

    /**
     * One page of history for a room, newest first.
     * Phase 5 will reverse pages so the UI can show newest at the bottom.
     */
    @Query("""
            select m from Message m
            where m.room.id = :roomId
            order by m.createdAt desc, m.id desc
            """)
    Page<Message> findPageByRoomId(@Param("roomId") Long roomId, Pageable pageable);
}
