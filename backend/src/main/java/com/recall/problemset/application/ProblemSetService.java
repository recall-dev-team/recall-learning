package com.recall.problemset.application;

import com.recall.global.config.ClockConfig;
import com.recall.global.error.BusinessException;
import com.recall.global.error.GlobalErrorCode;
import com.recall.problemset.application.dto.ProblemSetDetailResponse;
import com.recall.problemset.application.dto.ProblemSetGuideResponse;
import com.recall.problemset.application.dto.ProblemSetResponse;
import com.recall.problemset.application.dto.ProblemSetSummaryResponse;
import com.recall.problemset.application.dto.QuestionRequest;
import com.recall.problemset.application.dto.UploadProblemSetRequest;
import com.recall.problemset.domain.ProblemSet;
import com.recall.problemset.domain.ProblemSetErrorCode;
import com.recall.problemset.domain.ProblemSetRepository;
import com.recall.problemset.domain.ProblemSetValidator;
import com.recall.problemset.domain.Question;
import com.recall.problemset.domain.QuestionCount;
import com.recall.problemset.domain.QuestionRepository;
import com.recall.study.application.StudyAccessReader;
import com.recall.user.application.UserProfileReader;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 문제집 보관함 API: 업로드, 목록, 상세, 삭제, 만들기 안내 (docs/API_SPEC.md "문제집", docs/DOMAIN_RULES.md "문제집").
 *
 * <p>스터디 구성원 확인은 study의 계약, 올린 사람 닉네임은 user의 계약으로 받습니다 (docs/CONVENTIONS.md "도메인 간 계약").
 */
@Service
public class ProblemSetService {

    private final ProblemSetRepository problemSetRepository;
    private final QuestionRepository questionRepository;
    private final StudyAccessReader studyAccessReader;
    private final UserProfileReader userProfileReader;

    public ProblemSetService(ProblemSetRepository problemSetRepository, QuestionRepository questionRepository,
                             StudyAccessReader studyAccessReader, UserProfileReader userProfileReader) {
        this.problemSetRepository = problemSetRepository;
        this.questionRepository = questionRepository;
        this.studyAccessReader = studyAccessReader;
        this.userProfileReader = userProfileReader;
    }

    /** 업로드만으로는 아무에게도 학습 문제가 열리지 않습니다. 문제 순서는 요청의 순서(1부터)입니다. */
    @Transactional
    public ProblemSetResponse upload(Long userId, Long studyId, UploadProblemSetRequest request) {
        studyAccessReader.requireMember(userId, studyId);
        List<ProblemSetValidator.Violation> violations =
                ProblemSetValidator.validate(request.title(), request.questions());
        if (!violations.isEmpty()) {
            throw new BusinessException(ProblemSetErrorCode.INVALID_PROBLEM_SET, violations);
        }

        ProblemSet problemSet = problemSetRepository.save(ProblemSet.create(studyId, userId, request.title()));
        List<QuestionRequest> questions = request.questions();
        for (int i = 0; i < questions.size(); i++) {
            QuestionRequest q = questions.get(i);
            questionRepository.save(Question.create(problemSet, i + 1, q.question(), q.answer(), q.criterion()));
        }
        return new ProblemSetResponse(problemSet.getId(), problemSet.getTitle(), questions.size());
    }

    @Transactional(readOnly = true)
    public List<ProblemSetSummaryResponse> list(Long userId, Long studyId) {
        studyAccessReader.requireMember(userId, studyId);
        List<ProblemSet> problemSets = problemSetRepository.findAllByStudyIdOrderByIdDesc(studyId);
        if (problemSets.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> counts = questionRepository.countByProblemSetIds(
                        problemSets.stream().map(ProblemSet::getId).toList()).stream()
                .collect(Collectors.toMap(QuestionCount::problemSetId, QuestionCount::count));
        Map<Long, String> nicknames = userProfileReader.nicknames(
                problemSets.stream().map(ProblemSet::getUploaderId).toList());

        return problemSets.stream()
                .map(ps -> new ProblemSetSummaryResponse(ps.getId(), ps.getTitle(),
                        nicknames.get(ps.getUploaderId()), counts.getOrDefault(ps.getId(), 0L), ps.isInUse(),
                        // 명세 형식(초까지)으로 자른다. DB는 DATETIME(6) 그대로 (docs/API_SPEC.md "공통")
                        ps.getCreatedAt().truncatedTo(ChronoUnit.SECONDS).atZone(ClockConfig.SERVICE_ZONE)
                                .toOffsetDateTime()))
                .toList();
    }

    /** 질문만 돌려줍니다. 없는 문제집은 404, 다른 스터디의 문제집은 403입니다. */
    @Transactional(readOnly = true)
    public ProblemSetDetailResponse detail(Long userId, Long problemSetId) {
        ProblemSet problemSet = problemSetRepository.findById(problemSetId)
                .orElseThrow(() -> new BusinessException(GlobalErrorCode.NOT_FOUND));
        studyAccessReader.requireMember(userId, problemSet.getStudyId());

        List<ProblemSetDetailResponse.QuestionItem> questions =
                questionRepository.findAllWithProblemSetByProblemSetId(problemSetId).stream()
                        .map(q -> new ProblemSetDetailResponse.QuestionItem(q.getId(), q.getOrderNo(), q.getContent()))
                        .toList();
        String nickname = userProfileReader.nicknames(List.of(problemSet.getUploaderId())).get(problemSet.getUploaderId());
        return new ProblemSetDetailResponse(problemSet.getId(), problemSet.getTitle(), nickname, questions);
    }

    /**
     * 올린 사람만, 모임 범위에 쓰이기 전({@code inUse}가 false)에만 지웁니다. 범위에 쓰인 적이 없으면 풀이 기록도 없으므로
     * 문제집과 문제를 실제로 지웁니다.
     *
     * <p>문제집 행을 잠그고 {@code inUse}를 확인합니다. 모임이 같은 문제집을 사용 중으로 표시하는 갱신이 먼저 끝났으면 잠금이
     * 풀린 뒤 {@code inUse}가 true로 보여 400이 되고, 삭제가 먼저면 그 갱신은 삭제가 끝날 때까지 기다립니다.
     */
    @Transactional
    public void delete(Long userId, Long problemSetId) {
        ProblemSet problemSet = problemSetRepository.findByIdForUpdate(problemSetId)
                .orElseThrow(() -> new BusinessException(GlobalErrorCode.NOT_FOUND));
        studyAccessReader.requireMember(userId, problemSet.getStudyId());
        if (!problemSet.getUploaderId().equals(userId)) {
            throw new BusinessException(ProblemSetErrorCode.NOT_UPLOADER);
        }
        if (problemSet.isInUse()) {
            throw new BusinessException(ProblemSetErrorCode.PROBLEM_SET_IN_USE);
        }
        questionRepository.deleteByProblemSetId(problemSetId);
        problemSetRepository.delete(problemSet);
    }

    /** 문제 생성 프롬프트, 업로드 형식, 예시. 로그인한 사용자면 누구나 봅니다. */
    public ProblemSetGuideResponse guide() {
        return ProblemSetGuide.RESPONSE;
    }
}
