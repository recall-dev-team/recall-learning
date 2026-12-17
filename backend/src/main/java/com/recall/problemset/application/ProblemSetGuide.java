package com.recall.problemset.application;

import com.recall.problemset.application.dto.ProblemSetGuideResponse;
import com.recall.problemset.application.dto.QuestionRequest;
import com.recall.problemset.application.dto.UploadProblemSetRequest;
import com.recall.problemset.domain.ProblemSetValidator;
import java.util.List;

/**
 * 문제집 만들기 안내 내용입니다. 고정된 내용이라 서버에 상수로 둡니다. 형식의 제한 값은 업로드 검증({@link ProblemSetValidator})과
 * 같은 상수에서 가져와 안내와 검증이 어긋나지 않게 합니다. 요청 크기 1MB는 컨트롤러의 값과 같은지 테스트로 확인합니다.
 */
final class ProblemSetGuide {

    static final String PROMPT = """
            아래 학습 자료로 인출 학습용 문제집을 만들어 주세요.

            - 자료의 핵심 개념을 자기 말로 설명하게 하는 서술형 질문으로 만듭니다. 객관식이나 한 단어로 답하는 문제는 만들지 않습니다.
            - 문제마다 모범 답안(answer)과 O로 채점할 기준(criterion)을 씁니다. 기준은 "~을 모두 설명하면 O"처럼 한 문장으로 씁니다.
            - 문제는 %d~%d개, 제목은 %d자 이하로 만듭니다.
            - 결과는 내려받을 수 있는 .json 파일 하나로 만들어 줍니다. 파일 이름은 영문으로 짓고 UTF-8로 저장합니다.
            - 파일에는 아래 JSON 형식만 담습니다. 설명이나 주석, 코드 블록 표시(```)는 넣지 않습니다.
            - 파일을 만들 수 없으면 내려받기 링크를 지어내지 말고, 설명 없이 아래 JSON 형식만 코드 블록 하나로 출력합니다.

            {"title": "문제집 제목", "questions": [{"question": "질문", "answer": "모범 답안", "criterion": "O 기준"}]}

            [학습 자료]
            (여기에 정리한 내용을 붙여 넣으세요)
            """.formatted(ProblemSetValidator.MIN_QUESTIONS, ProblemSetValidator.MAX_QUESTIONS,
            ProblemSetValidator.MAX_TITLE_LENGTH);

    static final String FORMAT = """
            JSON 객체 하나를 올립니다.
            - title: 문제집 제목. 필수, %d자 이하
            - questions: 문제 목록. 필수, %d~%d개
            - 문제마다 question(질문), answer(모범 답안), criterion(O 기준)이 모두 필요하고 비어 있으면 안 됩니다. 각 항목은 UTF-8 %,d바이트 이하입니다.
            - 파일 전체는 1MB 이하입니다.
            - 올린 뒤에는 질문과 모범 답안을 고칠 수 없습니다. 잘못 올렸다면 모임 범위에 쓰기 전에 지우고 다시 올립니다.
            """.formatted(ProblemSetValidator.MAX_TITLE_LENGTH, ProblemSetValidator.MIN_QUESTIONS,
            ProblemSetValidator.MAX_QUESTIONS, ProblemSetValidator.MAX_TEXT_BYTES);

    static final UploadProblemSetRequest EXAMPLE = new UploadProblemSetRequest("운영체제 3장: 프로세스와 스레드", List.of(
            new QuestionRequest("프로세스와 스레드의 차이는 무엇인가?",
                    "프로세스는 독립된 메모리 공간을 가진 실행 단위이며, 스레드는 프로세스 내부의 자원을 공유하는 실행 흐름이다.",
                    "실행 단위와 메모리 공유 여부의 차이를 모두 설명하면 O"),
            new QuestionRequest("컨텍스트 스위칭이란 무엇이며 왜 비용이 드는가?",
                    "CPU가 실행 중인 작업을 바꿀 때 현재 상태를 저장하고 다음 작업의 상태를 불러오는 과정이다. 상태 저장·복원과 캐시 무효화 때문에 비용이 든다.",
                    "상태 저장·복원 과정과 비용이 드는 이유를 모두 설명하면 O")));

    static final ProblemSetGuideResponse RESPONSE = new ProblemSetGuideResponse(PROMPT, FORMAT, EXAMPLE);

    private ProblemSetGuide() {
    }
}
