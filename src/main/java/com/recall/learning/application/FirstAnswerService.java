package com.recall.learning.application;

import com.recall.global.error.BusinessException;
import com.recall.global.error.GlobalErrorCode;
import com.recall.learning.application.dto.FirstAnswersResponse;
import com.recall.learning.application.dto.FirstAnswersResponse.Answer;
import com.recall.learning.domain.AttemptRepository;
import com.recall.learning.domain.GradedFirstAnswer;
import com.recall.learning.domain.LearningErrorCode;
import com.recall.meeting.application.OpenRangeReader;
import com.recall.problemset.application.QuestionReader;
import com.recall.problemset.application.dto.QuestionInfo;
import com.recall.study.application.StudyAccessReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 첫 답변 비교 (docs/DOMAIN_RULES.md). 사용자와 답을 잇는 id는 이 클래스 밖으로 내보내지 않고 {@code mine}으로만 바꿉니다.
 */
@Service
public class FirstAnswerService {

    private final AttemptRepository attemptRepository;
    private final QuestionReader questionReader;
    private final StudyAccessReader studyAccessReader;
    private final OpenRangeReader openRangeReader;

    public FirstAnswerService(AttemptRepository attemptRepository, QuestionReader questionReader,
            StudyAccessReader studyAccessReader, OpenRangeReader openRangeReader) {
        this.attemptRepository = attemptRepository;
        this.questionReader = questionReader;
        this.studyAccessReader = studyAccessReader;
        this.openRangeReader = openRangeReader;
    }

    /**
     * 활동 중인 구성원이 채점까지 마친 첫 풀이를 순서를 섞어 돌려줍니다. 탈퇴한 구성원과 채점 전 풀이는 빠집니다.
     *
     * @throws BusinessException 없는 문제는 404 {@code NOT_FOUND}, 구성원이 아니면 403 {@code NOT_STUDY_MEMBER},
     *     열린 문제가 아니면 403 {@code QUESTION_NOT_OPEN}, 자기 첫 풀이를 채점하지 않았으면 403 {@code OWN_GRADING_REQUIRED}
     */
    @Transactional(readOnly = true)
    public FirstAnswersResponse firstAnswers(Long userId, Long questionId) {
        QuestionInfo question = questionReader.getQuestion(questionId)
                .orElseThrow(() -> new BusinessException(GlobalErrorCode.NOT_FOUND));
        studyAccessReader.requireMember(userId, question.studyId());
        if (!openRangeReader.isOpen(question.studyId(), questionId)) {
            throw new BusinessException(LearningErrorCode.QUESTION_NOT_OPEN);
        }

        List<GradedFirstAnswer> graded = attemptRepository.findGradedFirstAnswers(questionId,
                studyAccessReader.activeMemberIds(question.studyId()));
        if (graded.stream().noneMatch(a -> a.userId().equals(userId))) {
            throw new BusinessException(LearningErrorCode.OWN_GRADING_REQUIRED);
        }

        List<Answer> answers = new ArrayList<>(graded.size());
        for (GradedFirstAnswer a : graded) {
            answers.add(new Answer(a.answer(), a.confidence(), a.result(), a.criterionSnapshot(),
                    a.userId().equals(userId)));
        }
        // 조회 순서(id 순)가 제출 순서를 드러내지 않도록 섞는다
        Collections.shuffle(answers);
        return new FirstAnswersResponse(questionId, question.criterion(), answers);
    }
}
