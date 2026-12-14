package com.recall.study.infrastructure;

import com.recall.study.domain.Study;
import com.recall.study.domain.StudyRepository;
import org.springframework.data.jpa.repository.JpaRepository;

interface StudyJpaRepository extends JpaRepository<Study, Long>, StudyRepository {
}
