package com.recall.meeting.application;

import com.recall.meeting.application.dto.CurrentRangeInfo;
import com.recall.meeting.application.dto.PreviousRangeQuestionInfo;
import com.recall.meeting.domain.Meeting;
import com.recall.meeting.domain.MeetingQuestion;
import com.recall.meeting.domain.MeetingQuestionRepository;
import com.recall.meeting.domain.MeetingRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * learning에 제공하는 meeting 계약: 학습할 수 있는(열린) 범위.
 *
 * <p>공통 규칙: 권한은 부르는 쪽이 먼저 확인하고, 이 계약은 다시 확인하지 않습니다. 새 트랜잭션을 열지 않으며,
 * 결과가 없으면 예외 대신 {@link Optional#empty()} 또는 빈 목록을 돌려줍니다.
 *
 * <p>"현재 범위"는 진행 중인 모임의 범위, "이전 범위"는 완료된 모임들의 범위입니다. 모임 취소는 모임을 실제로 지우므로
 * 이 두 가지 말고 다른 상태의 범위는 없습니다.
 */
@Component
public class OpenRangeReader {

    private final MeetingRepository meetingRepository;
    private final MeetingQuestionRepository meetingQuestionRepository;

    public OpenRangeReader(MeetingRepository meetingRepository, MeetingQuestionRepository meetingQuestionRepository) {
        this.meetingRepository = meetingRepository;
        this.meetingQuestionRepository = meetingQuestionRepository;
    }

    /** 진행 중인 모임과 범위 문제(범위 순서). 진행 중인 모임이 없으면 empty. */
    public Optional<CurrentRangeInfo> currentRange(Long studyId) {
        return meetingRepository.findInProgressByStudyId(studyId)
                .map(this::toCurrentRangeInfo);
    }

    /** 이전(완료된) 모임 범위의 문제와 그 모임. 완료 순서(오래된 모임부터), 모임 안에서는 범위 순서. 없으면 빈 목록. */
    public List<PreviousRangeQuestionInfo> previousRangeQuestions(Long studyId) {
        return meetingQuestionRepository.findCompletedRangesWithMeetingByStudyId(studyId).stream()
                .map(OpenRangeReader::toPreviousRangeQuestionInfo)
                .toList();
    }

    /** 현재·이전 범위에 들어간 문제인가. 다른 스터디의 범위에 든 문제는 false. */
    public boolean isOpen(Long studyId, Long questionId) {
        return meetingQuestionRepository.existsInStudyRange(studyId, questionId);
    }

    private CurrentRangeInfo toCurrentRangeInfo(Meeting meeting) {
        List<Long> questionIds = meetingQuestionRepository.findQuestionIdsByMeetingId(meeting.getId());
        return new CurrentRangeInfo(meeting.getId(), meeting.getTitle(), meeting.getMeetingDate(), questionIds);
    }

    private static PreviousRangeQuestionInfo toPreviousRangeQuestionInfo(MeetingQuestion row) {
        Meeting meeting = row.getMeeting();
        return new PreviousRangeQuestionInfo(row.getQuestionId(), meeting.getId(), meeting.getTitle());
    }
}
