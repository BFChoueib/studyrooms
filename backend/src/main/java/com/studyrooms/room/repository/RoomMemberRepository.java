package com.studyrooms.room.repository;

import com.studyrooms.room.entity.RoomMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RoomMemberRepository extends JpaRepository<RoomMember, Long> {

    Optional<RoomMember> findByRoom_IdAndUser_Id(Long roomId, Long userId);

    boolean existsByRoom_IdAndUser_Id(Long roomId, Long userId);

    List<RoomMember> findByRoom_Id(Long roomId);

    List<RoomMember> findByUser_Id(Long userId);

    long countByRoom_Id(Long roomId);

    void deleteByRoom_IdAndUser_Id(Long roomId, Long userId);

    /** Room ids the user belongs to (lightweight: no entities loaded). */
    @Query("select rm.room.id from RoomMember rm where rm.user.id = :userId")
    List<Long> findRoomIdsByUserId(@Param("userId") Long userId);

    /**
     * Idempotent join at the database level:
     * ON CONFLICT DO NOTHING means a double-click never creates duplicate rows
     * and never throws a 500.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into room_members (room_id, user_id)
            values (:roomId, :userId)
            on conflict (room_id, user_id) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(@Param("roomId") Long roomId, @Param("userId") Long userId);

    /** Member counts for several rooms in a single query (no N+1). */
    @Query("""
            select rm.room.id as roomId, count(rm) as memberCount
            from RoomMember rm
            where rm.room.id in :roomIds
            group by rm.room.id
            """)
    List<RoomMemberCount> countMembersByRoomIds(@Param("roomIds") Collection<Long> roomIds);

    /**
     * Members of a room with their user loaded in the same query.
     * Avoids the N+1 problem when rendering the members list.
     */
    @Query("""
            select rm from RoomMember rm
            join fetch rm.user
            where rm.room.id = :roomId
            order by rm.joinedAt asc
            """)
    List<RoomMember> findMembersWithUser(@Param("roomId") Long roomId);

    /** Rooms the given user has joined (room + creator preloaded). */
    @Query("""
            select rm from RoomMember rm
            join fetch rm.room r
            join fetch r.createdBy
            where rm.user.id = :userId
            order by rm.joinedAt desc
            """)
    List<RoomMember> findMembershipsWithRoom(@Param("userId") Long userId);

    /** Spring Data projection for countMembersByRoomIds. */
    interface RoomMemberCount {
        Long getRoomId();

        Long getMemberCount();
    }
}
