package com.recall.learning.application;

import com.recall.global.error.BusinessException;
import com.recall.global.error.GlobalErrorCode;
import com.recall.learning.application.dto.AttemptInProgressDetail;
import com.recall.learning.application.dto.AttemptResponse;
import com.recall.learning.application.dto.GradeRequest;
import com.recall.learning.application.dto.GradeResponse;
import com.recall.learning.application.dto.QuestionToSolveResponse;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.learning.application.dto.SubmitAttemptResponse;
import com.recall.learning.domain.Attempt;
import com.recall.learning.domain.AttemptRepository;
import com.recall.learning.domain.AttemptStatus;
import com.recall.learning.domain.LearningErrorCode;
import com.recall.learning.domain.LearningType;
import com.recall.learning.domain.ReviewState;
import com.recall.learning.domain.ReviewStateRepository;
import com.recall.meeting.application.OpenRangeReader;
import com.recall.problemset.application.QuestionReader;
import com.recall.problemset.application.dto.QuestionInfo;
import com.recall.study.application.StudyAccessReader;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 풀이 제출, 조회, 채점 (docs/API_SPEC.md "개인 학습").
 *
 * <p>고유 제약 위반은 트랜잭션이 끝난 뒤에만 응답 코드로 바꿀 수 있어(위반이 난 트랜잭션과 영속성 컨텍스트는 더 쓸 수 없음),
 * 저장 트랜잭션을 {@link TransactionTemplate}으로 감싸고 그 밖에서 예외를 잡습니다.
 * 같은 클래스 안의 {@code @Transactional} 자기 호출은 동작하지 않기 때문입니다.
 *
 * <p>본인 것이 아니거나 없는 풀이는 조회와 채점 모두 같은 404 {@code NOT_FOUND}입니다.
 */
@Service
public class AttemptService {

    static final String FIRST_FLAG_CONSTRAINT = "uk_attempt_user_id_question_id_first_flag";
    static final String OPEN_FLAG_CONSTRAINT = "uk_attempt_user_id_question_id_open_flag";
    static final String REVIEW_STATE_CONSTRAINT = "uk_review_state_user_id_question_id";
    private static final String DEADLOCK_SQL_STATE = "40001";
    private static final int MAX_TRIES = 3;

    private final AttemptRepository attemptRepository;
    private final ReviewStateRepository reviewStateRepository;
    private final QuestionReader questionReader;
    private final StudyAccessReader studyAccessReader;
    private final OpenRangeReader openRangeReader;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;

    public AttemptService(AttemptRepository attemptRepository, ReviewStateRepository reviewStateRepository,
            QuestionReader questionReader, StudyAccessReader studyAccessReader, OpenRangeReader openRangeReader,
            Clock clock, PlatformTransactionManager transactionManager) {
        this.attemptRepository = attemptRepository;
        this.reviewStateRepository = reviewStateRepository;
        this.questionReader = questionReader;
        this.studyAccessReader = studyAccessReader;
        this.openRangeReader = openRangeReader;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.readOnlyTx = new TransactionTemplate(transactionManager);
        this.readOnlyTx.setReadOnly(true);
    }

    /** 문제 보기: 문제 내용과, 내가 이 문제에 답을 낸 적이 있는지(type), 채점 전 풀이(unfinishedAttemptId). */
    public QuestionToSolveResponse getQuestionToSolve(Long userId, Long questionId) {
        QuestionInfo question = requireOpenQuestion(userId, questionId);
        return readOnlyTx.execute(status -> {
            Attempt open = attemptRepository.findOpenAttempt(userId, questionId).orElse(null);
            boolean answered = open != null || attemptRepository.existsByUserIdAndQuestionId(userId, questionId);
            return new QuestionToSolveResponse(question.questionId(), question.content(),
                    answered ? LearningType.REVIEW : LearningType.NEW, open == null ? null : open.getId());
        });
    }

    /** 풀이를 제출합니다. 이 응답에서 처음으로 정답과 O 기준을 내려주며, 이때의 O 기준을 풀이에 복사해 저장합니다. */
    public SubmitAttemptResponse submit(Long userId, Long questionId, SubmitAttemptRequest request) {
        QuestionInfo question = requireOpenQuestion(userId, questionId);
        return retryOnDeadlock(() -> {
            try {
                Attempt saved = tx.execute(status -> saveNewAttempt(userId, question, request));
                return new SubmitAttemptResponse(saved.getId(), saved.getStatus(), saved.isFirst(),
                        question.modelAnswer(), saved.getCriterionSnapshot());
            } catch (DataIntegrityViolationException e) {
                if (!violates(e, FIRST_FLAG_CONSTRAINT, OPEN_FLAG_CONSTRAINT)) {
                    throw e;
                }
                // 동시 제출에서 진 쪽: 먼저 저장된 풀이를 새로 읽는다. 이미 채점되어 없으면 details는 비운다.
                throw inProgress(attemptRepository.findOpenAttempt(userId, questionId).orElse(null));
            }
        });
    }

    /** 문제 확인, 스터디 구성원 확인, 열린 문제 확인을 이 순서로 합니다. 문제 보기와 제출이 같이 씁니다. */
    private QuestionInfo requireOpenQuestion(Long userId, Long questionId) {
        QuestionInfo question = findQuestion(questionId);
        studyAccessReader.requireMember(userId, question.studyId());
        if (!openRangeReader.isOpen(question.studyId(), questionId)) {
            throw new BusinessException(LearningErrorCode.QUESTION_NOT_OPEN);
        }
        return question;
    }

    private Attempt saveNewAttempt(Long userId, QuestionInfo question, SubmitAttemptRequest request) {
        Long questionId = question.questionId();
        attemptRepository.findOpenAttempt(userId, questionId).ifPresent(open -> {
            throw inProgress(open);
        });
        boolean first = !attemptRepository.existsByUserIdAndQuestionId(userId, questionId);
        return attemptRepository.save(Attempt.submit(userId, questionId, request.answer(), request.confidence(),
                question.criterion(), first));
    }

    private static BusinessException inProgress(Attempt open) {
        List<AttemptInProgressDetail> details =
                open == null ? List.of() : List.of(new AttemptInProgressDetail(open.getId()));
        return new BusinessException(LearningErrorCode.ATTEMPT_IN_PROGRESS, details);
    }

    /** 본인의 풀이를 조회합니다. 기준은 제출 당시 저장한 값입니다. */
    public AttemptResponse getAttempt(Long userId, Long attemptId) {
        return readOnlyTx.execute(status -> {
            Attempt attempt = findOwnAttempt(userId, attemptId);
            QuestionInfo question = findQuestion(attempt.getQuestionId());
            return new AttemptResponse(attempt.getId(), attempt.getQuestionId(), attempt.getAnswer(),
                    attempt.getConfidence(), question.modelAnswer(), attempt.getCriterionSnapshot(),
                    attempt.getStatus(), attempt.getResult());
        });
    }

    /** 채점 저장과 복습 일정 갱신(첫 채점이면 생성)을 한 트랜잭션으로 합니다. */
    public GradeResponse grade(Long userId, Long attemptId, GradeRequest request) {
        return retryOnDeadlock(() -> {
            try {
                return tx.execute(status -> gradeInTransaction(userId, attemptId, request));
            } catch (DataIntegrityViolationException e) {
                if (violates(e, REVIEW_STATE_CONSTRAINT)) {
                    throw new BusinessException(GlobalErrorCode.CONCURRENT_MODIFICATION);
                }
                throw e;
            }
        });
    }

    private GradeResponse gradeInTransaction(Long userId, Long attemptId, GradeRequest request) {
        Attempt attempt = findOwnAttempt(userId, attemptId);
        if (attempt.getStatus() == AttemptStatus.GRADED) {
            throw new BusinessException(LearningErrorCode.ALREADY_GRADED);
        }
        // 채점 시각과 채점일은 Clock을 한 번만 읽어 같이 쓴다
        LocalDateTime gradedAt = LocalDateTime.now(clock);
        LocalDate gradedDate = gradedAt.toLocalDate();

        ReviewState state = reviewStateRepository.findForGrading(userId, attempt.getQuestionId()).orElse(null);
        attempt.grade(request.result(), gradedAt);
        boolean confidentWrong = attempt.isConfidentWrong();
        if (state == null) {
            state = reviewStateRepository.save(ReviewState.firstGrade(userId, attempt.getQuestionId(),
                    request.result(), confidentWrong, gradedDate));
        } else {
            state.applyGrade(request.result(), confidentWrong, gradedDate);
        }
        return new GradeResponse(attempt.getId(), request.result(), state.getStep(), state.getNextReviewDate());
    }

    private QuestionInfo findQuestion(Long questionId) {
        return questionReader.getQuestion(questionId)
                .orElseThrow(() -> new BusinessException(GlobalErrorCode.NOT_FOUND));
    }

    private Attempt findOwnAttempt(Long userId, Long attemptId) {
        return attemptRepository.findById(attemptId)
                .filter(attempt -> attempt.getUserId().equals(userId))
                .orElseThrow(() -> new BusinessException(GlobalErrorCode.NOT_FOUND));
    }

    /**
     * 교착 상태(SQLState 40001)로 실패하면 저장 트랜잭션 전체를 새로 시도합니다(처음 포함 최대 {@value #MAX_TRIES}번).
     * DB가 그 트랜잭션을 이미 롤백했으므로 다시 해도 안전하고, 다시 하면 기존 확인이 먼저 저장된 결과를 보고
     * {@code ATTEMPT_IN_PROGRESS}나 {@code ALREADY_GRADED}를 냅니다. 락 대기 시간 초과(HY000)는 한 번에 오래 걸려
     * 재시도하지 않습니다. 모두 실패하면 마지막 예외를 그대로 던집니다.
     */
    private static <T> T retryOnDeadlock(Supplier<T> action) {
        for (int tries = 1;; tries++) {
            try {
                return action.get();
            } catch (RuntimeException e) {
                if (tries >= MAX_TRIES || !isDeadlock(e)) {
                    throw e;
                }
            }
        }
    }

    private static boolean isDeadlock(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException sql && DEADLOCK_SQL_STATE.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    /** 원인 예외 어디에든 그 고유 제약 이름이 있으면 true. MySQL은 "attempt.uk_..."처럼 테이블 이름을 붙이기도 합니다. */
    private static boolean violates(DataIntegrityViolationException e, String... constraintNames) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            String message = t.getMessage();
            if (message == null) {
                continue;
            }
            for (String name : constraintNames) {
                if (message.contains(name)) {
                    return true;
                }
            }
        }
        return false;
    }
}
