package com.studyrooms.message.repository;

import com.studyrooms.message.entity.Message;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {

    /** Highest message id in a room, used for read cursors and unread badges. */
    @Query("select max(m.id) from Message m where m.room.id = :roomId")
    Long findMaxIdByRoomId(@Param("roomId") Long roomId);

    /**
     * Unread messages per room for one user: messages newer than their read
     * cursor, excluding messages they wrote themselves.
     */
    @Query("""
            select m.room.id as roomId, count(m) as unreadCount
            from Message m
            where m.room.id in :roomIds
              and m.sender.id <> :userId
              and m.id > coalesce(
                    (select rrs.lastReadMessageId from RoomReadState rrs
                     where rrs.room.id = m.room.id and rrs.user.id = :userId), 0)
            group by m.room.id
            """)
    List<RoomUnreadCount> countUnreadByRoomIds(@Param("roomIds") Collection<Long> roomIds,
                                               @Param("userId") Long userId);

    /**
     * Newest messages of a room (first page).
     * join fetch sender avoids the N+1 problem when mapping DTOs.
     */
    @Query("""
            select m from Message m
            join fetch m.sender
            where m.room.id = :roomId
            order by m.id desc
            """)
    List<Message> findLatest(@Param("roomId") Long roomId, Pageable pageable);

    /**
     * Older messages than the cursor id, still newest first.
     * Cursor pagination (id < before) is stable even while new messages arrive,
     * unlike OFFSET-based pagination which can duplicate/skip rows.
     */
    @Query("""
            select m from Message m
            join fetch m.sender
            where m.room.id = :roomId and m.id < :beforeId
            order by m.id desc
            """)
    List<Message> findOlderThan(@Param("roomId") Long roomId,
                                @Param("beforeId") Long beforeId,
                                Pageable pageable);

    interface RoomUnreadCount {
        Long getRoomId();

        Long getUnreadCount();
    }
}
