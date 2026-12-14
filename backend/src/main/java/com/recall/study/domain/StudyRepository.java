package com.recall.study.domain;

import java.util.Optional;

public interface StudyRepository {

    Study save(Study study);

    Optional<Study> findById(Long id);

    Optional<Study> findByInviteCode(String inviteCode);

    boolean existsByInviteCode(String inviteCode);
}
