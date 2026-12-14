package com.recall.meeting.infrastructure;

import com.recall.meeting.domain.AgendaItem;
import com.recall.meeting.domain.AgendaItemRepository;
import org.springframework.data.jpa.repository.JpaRepository;

interface AgendaItemJpaRepository extends JpaRepository<AgendaItem, Long>, AgendaItemRepository {
}
