package com.recall.meeting.presentation;

import com.recall.meeting.application.DiscussionService;
import com.recall.meeting.application.dto.AgendaItemResponse;
import com.recall.meeting.application.dto.AgendaRequest;
import com.recall.meeting.application.dto.AgendaResultRequest;
import com.recall.meeting.application.dto.AgendaResultResponse;
import com.recall.meeting.application.dto.CandidateResponse;
import com.recall.meeting.application.dto.CompleteMeetingResponse;
import com.recall.meeting.application.dto.QuestionStatResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 첫 풀이 통계, 토론 후보, 안건, 토론 결과, 모임 완료입니다. 모두 로그인이 필요합니다. */
@RestController
public class DiscussionController {

    private final DiscussionService discussionService;

    public DiscussionController(DiscussionService discussionService) {
        this.discussionService = discussionService;
    }

    @GetMapping("/api/meetings/{meetingId}/question-stats")
    public List<QuestionStatResponse> questionStats(@AuthenticationPrincipal Long userId,
            @PathVariable Long meetingId) {
        return discussionService.questionStats(userId, meetingId);
    }

    @GetMapping("/api/meetings/{meetingId}/candidates")
    public List<CandidateResponse> candidates(@AuthenticationPrincipal Long userId, @PathVariable Long meetingId) {
        return discussionService.candidates(userId, meetingId);
    }

    @PutMapping("/api/meetings/{meetingId}/agenda")
    public List<AgendaItemResponse> confirmAgenda(@AuthenticationPrincipal Long userId, @PathVariable Long meetingId,
            @Valid @RequestBody AgendaRequest request) {
        return discussionService.confirmAgenda(userId, meetingId, request);
    }

    @GetMapping("/api/meetings/{meetingId}/agenda")
    public List<AgendaItemResponse> agenda(@AuthenticationPrincipal Long userId, @PathVariable Long meetingId) {
        return discussionService.agenda(userId, meetingId);
    }

    @PutMapping("/api/meetings/{meetingId}/agenda/{questionId}/result")
    public AgendaResultResponse saveResult(@AuthenticationPrincipal Long userId, @PathVariable Long meetingId,
            @PathVariable Long questionId, @Valid @RequestBody AgendaResultRequest request) {
        return discussionService.saveResult(userId, meetingId, questionId, request);
    }

    @PostMapping("/api/meetings/{meetingId}/complete")
    public CompleteMeetingResponse complete(@AuthenticationPrincipal Long userId, @PathVariable Long meetingId) {
        return discussionService.complete(userId, meetingId);
    }
}
