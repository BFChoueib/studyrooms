package com.studyrooms.room.repository;

import com.studyrooms.room.entity.RoomMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RoomMemberRepository extends JpaRepository<RoomMember, Long> {

    Optional<RoomMember> findByRoom_IdAndUser_Id(Long roomId, Long userId);

    boolean existsByRoom_IdAndUser_Id(Long roomId, Long userId);

    List<RoomMember> findByRoom_Id(Long roomId);

    List<RoomMember> findByUser_Id(Long userId);

    long countByRoom_Id(Long roomId);

    void deleteByRoom_IdAndUser_Id(Long roomId, Long userId);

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

    /** Rooms the given user has joined (with room data preloaded). */
    @Query("""
            select rm from RoomMember rm
            join fetch rm.room
            where rm.user.id = :userId
            order by rm.joinedAt desc
            """)
    List<RoomMember> findMembershipsWithRoom(@Param("userId") Long userId);
}
