package com.recall.problemset.application;

import com.recall.global.error.BusinessException;
import com.recall.problemset.domain.ProblemSetErrorCode;
import com.recall.problemset.domain.ProblemSetValidator;
import java.util.List;

/**
 * 문제집 업로드 본문을 읽다가 실패했을 때의 오류. 본문은 컨트롤러가 직접 읽지만(요청 크기 제한), presentation은 domain을
 * 부르지 않으므로 오류 코드와 details 모양은 여기서 만듭니다 (docs/CONVENTIONS.md "계층", docs/DOMAIN_RULES.md "문제집").
 */
public final class ProblemSetUploadErrors {

    private ProblemSetUploadErrors() {
    }

    /** JSON 문법이 틀렸거나 본문이 비었을 때. */
    public static BusinessException malformed() {
        return new BusinessException(ProblemSetErrorCode.INVALID_PROBLEM_SET);
    }

    /** 요청 본문이 1MB를 넘을 때. */
    public static BusinessException tooLarge() {
        return new BusinessException(ProblemSetErrorCode.INVALID_PROBLEM_SET,
                List.of(new ProblemSetValidator.Violation(null, null, "요청 크기는 1MB 이하여야 합니다.")));
    }
}
