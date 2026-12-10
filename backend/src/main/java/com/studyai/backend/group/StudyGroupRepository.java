package com.studyai.backend.group;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StudyGroupRepository extends JpaRepository<StudyGroup, Long> {

    Optional<StudyGroup> findByInviteCode(String inviteCode);

    boolean existsByInviteCode(String inviteCode);

    // owner는 User 객체라서 owner.id로 찾는다: WHERE owner_id = ? ORDER BY id
    List<StudyGroup> findByOwnerIdOrderById(Long ownerId);
}
