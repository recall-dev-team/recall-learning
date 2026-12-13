package com.recall.meeting.presentation;

import com.recall.meeting.application.MeetingService;
import com.recall.meeting.application.dto.CreateMeetingRequest;
import com.recall.meeting.application.dto.MeetingProgressResponse;
import com.recall.meeting.application.dto.MeetingResponse;
import com.recall.meeting.application.dto.RangeOptionResponse;
import com.recall.meeting.application.dto.UpdateMeetingRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.node.NullNode;

/** 모임 만들기, 범위로 고를 문제, 진행 중인 모임, 모임 변경, 학습 현황입니다. 모두 로그인이 필요합니다. */
@RestController
public class MeetingController {

    private final MeetingService meetingService;

    public MeetingController(MeetingService meetingService) {
        this.meetingService = meetingService;
    }

    @PostMapping("/api/studies/{studyId}/meetings")
    public ResponseEntity<MeetingResponse> create(@AuthenticationPrincipal Long userId, @PathVariable Long studyId,
            @Valid @RequestBody CreateMeetingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(meetingService.create(userId, studyId, request));
    }

    @GetMapping("/api/studies/{studyId}/meetings/range-options")
    public List<RangeOptionResponse> rangeOptions(@AuthenticationPrincipal Long userId, @PathVariable Long studyId,
            @RequestParam List<Long> problemSetIds) {
        return meetingService.rangeOptions(userId, studyId, problemSetIds);
    }

    /** 진행 중인 모임이 없으면 본문이 JSON {@code null}입니다. null을 그대로 돌려주면 본문이 비므로 {@link NullNode}로 씁니다. */
    @GetMapping("/api/studies/{studyId}/meetings/current")
    public Object current(@AuthenticationPrincipal Long userId, @PathVariable Long studyId) {
        return meetingService.current(userId, studyId).<Object>map(meeting -> meeting)
                .orElse(NullNode.getInstance());
    }

    @PatchMapping("/api/meetings/{meetingId}")
    public MeetingResponse update(@AuthenticationPrincipal Long userId, @PathVariable Long meetingId,
            @Valid @RequestBody UpdateMeetingRequest request) {
        return meetingService.update(userId, meetingId, request);
    }

    @GetMapping("/api/meetings/{meetingId}/progress")
    public MeetingProgressResponse progress(@AuthenticationPrincipal Long userId, @PathVariable Long meetingId) {
        return meetingService.progress(userId, meetingId);
    }
}
