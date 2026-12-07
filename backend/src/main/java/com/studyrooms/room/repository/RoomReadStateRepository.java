package com.studyrooms.room.repository;

import com.studyrooms.room.entity.RoomReadState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomReadStateRepository extends JpaRepository<RoomReadState, Long> {

    /**
     * Upserts the read cursor and never moves it backwards:
     * greatest(existing, incoming).
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into room_read_states (room_id, user_id, last_read_message_id, updated_at)
            values (:roomId, :userId, :lastReadMessageId, now())
            on conflict (room_id, user_id) do update
            set last_read_message_id = greatest(
                    coalesce(room_read_states.last_read_message_id, 0),
                    coalesce(excluded.last_read_message_id, 0)),
                updated_at = now()
            """, nativeQuery = true)
    int markRead(@Param("roomId") Long roomId,
                 @Param("userId") Long userId,
                 @Param("lastReadMessageId") Long lastReadMessageId);
}
