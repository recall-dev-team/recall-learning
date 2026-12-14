-- V1: 모든 도메인이 쓰는 공통 테이블을 만든다.
-- 기준: docs/ERD.md §3(엔티티), §5(고유 제약), §6(조회용 인덱스)
--
-- 규칙
-- - 공통 필드: id, created_at, updated_at (DEC-004)
-- - ERD에 "NULL 허용"이라고 적지 않은 열은 NOT NULL
-- - ~_flag 열: 조건에 맞는 행만 1, 나머지는 NULL. 고유 제약에서 NULL끼리는 겹치지 않으므로 1인 행만 하나로 제한된다
-- - 외래 키는 DB에 모두 건다 (ERD.md §1). 삭제 시 연쇄 삭제는 하지 않는다
-- - 열 길이는 명세에 없는 값을 이 파일에서 정했다 (ERD.md §7)
-- - 모임 학습 범위는 문제 단위다(meeting_question). 같은 문제는 한 모임의 범위에만 들어간다 (ERD.md §5)

-- ---------------------------------------------------------------------------
-- user
-- ---------------------------------------------------------------------------

CREATE TABLE users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    provider      VARCHAR(20)  NOT NULL COMMENT 'GOOGLE, NAVER, KAKAO, DEV',
    provider_id   VARCHAR(100) NOT NULL COMMENT '제공자가 주는 사용자 고유 번호',
    email         VARCHAR(255) NULL,
    nickname      VARCHAR(20)  NOT NULL,
    last_login_at DATETIME(6)  NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_provider_provider_id UNIQUE (provider, provider_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE refresh_token (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    BIGINT      NOT NULL,
    token_hash CHAR(64)    NOT NULL COMMENT 'SHA-256 해시 (16진수 64자)',
    expires_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_refresh_token_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_token_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------
-- study
-- ---------------------------------------------------------------------------

CREATE TABLE study (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    name        VARCHAR(50) NOT NULL,
    invite_code CHAR(6)     NOT NULL,
    created_at  DATETIME(6) NOT NULL,
    updated_at  DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_study_invite_code UNIQUE (invite_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE study_member (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    study_id    BIGINT      NOT NULL,
    user_id     BIGINT      NOT NULL,
    role        VARCHAR(20) NOT NULL COMMENT 'LEADER, MEMBER',
    status      VARCHAR(20) NOT NULL COMMENT 'ACTIVE, LEFT',
    active_flag TINYINT     NULL COMMENT 'ACTIVE면 1, LEFT면 NULL',
    created_at  DATETIME(6) NOT NULL,
    updated_at  DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_study_member_study_id_user_id UNIQUE (study_id, user_id),
    CONSTRAINT uk_study_member_user_id_active_flag UNIQUE (user_id, active_flag),
    CONSTRAINT fk_study_member_study FOREIGN KEY (study_id) REFERENCES study (id),
    CONSTRAINT fk_study_member_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------
-- problemset
-- ---------------------------------------------------------------------------

CREATE TABLE problem_set (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    study_id    BIGINT       NOT NULL,
    uploader_id BIGINT       NOT NULL,
    title       VARCHAR(100) NOT NULL,
    in_use      BOOLEAN      NOT NULL DEFAULT FALSE COMMENT '모임 범위에 쓰인 적 있음',
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_problem_set_study_id (study_id),
    CONSTRAINT fk_problem_set_study FOREIGN KEY (study_id) REFERENCES study (id),
    CONSTRAINT fk_problem_set_uploader FOREIGN KEY (uploader_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE question (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    problem_set_id BIGINT      NOT NULL,
    order_no       INT         NOT NULL,
    content        TEXT        NOT NULL,
    model_answer   TEXT        NOT NULL,
    criterion      TEXT        NOT NULL COMMENT '현재 O 기준',
    created_at     DATETIME(6) NOT NULL,
    updated_at     DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_question_problem_set_id_order_no UNIQUE (problem_set_id, order_no),
    CONSTRAINT fk_question_problem_set FOREIGN KEY (problem_set_id) REFERENCES problem_set (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------
-- meeting
-- ---------------------------------------------------------------------------

CREATE TABLE meeting (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    study_id         BIGINT       NOT NULL,
    title            VARCHAR(100) NOT NULL,
    meeting_date     DATE         NOT NULL,
    status           VARCHAR(20)  NOT NULL COMMENT 'IN_PROGRESS, COMPLETED',
    in_progress_flag TINYINT      NULL COMMENT '진행 중이면 1, 완료면 NULL',
    completed_at     DATETIME(6)  NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_meeting_study_id_in_progress_flag UNIQUE (study_id, in_progress_flag),
    INDEX idx_meeting_study_id_status (study_id, status),
    CONSTRAINT fk_meeting_study FOREIGN KEY (study_id) REFERENCES study (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE meeting_question (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    meeting_id  BIGINT      NOT NULL,
    question_id BIGINT      NOT NULL,
    order_no    INT         NOT NULL COMMENT '범위 안 순서',
    created_at  DATETIME(6) NOT NULL,
    updated_at  DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_meeting_question_question_id UNIQUE (question_id),
    CONSTRAINT uk_meeting_question_meeting_id_order_no UNIQUE (meeting_id, order_no),
    CONSTRAINT fk_meeting_question_meeting FOREIGN KEY (meeting_id) REFERENCES meeting (id),
    CONSTRAINT fk_meeting_question_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE agenda_item (
    id                       BIGINT       NOT NULL AUTO_INCREMENT,
    meeting_id               BIGINT       NOT NULL,
    question_id              BIGINT       NOT NULL,
    snapshot_first_attempts  INT          NOT NULL COMMENT '안건 확정 당시 첫 풀이 인원',
    snapshot_correct_rate    DECIMAL(5,4) NOT NULL COMMENT '안건 확정 당시 정답률 (0~1)',
    snapshot_confident_wrong INT          NOT NULL COMMENT '안건 확정 당시 확신 오답 인원',
    snapshot_reasons         VARCHAR(100) NOT NULL COMMENT 'CONFIDENT_WRONG,SPLIT 처럼 쉼표로',
    conclusion               TEXT         NULL,
    criterion_before         TEXT         NULL,
    criterion_after          TEXT         NULL,
    created_at               DATETIME(6)  NOT NULL,
    updated_at               DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_agenda_item_meeting_id_question_id UNIQUE (meeting_id, question_id),
    CONSTRAINT fk_agenda_item_meeting FOREIGN KEY (meeting_id) REFERENCES meeting (id),
    CONSTRAINT fk_agenda_item_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------
-- learning
-- ---------------------------------------------------------------------------

CREATE TABLE attempt (
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    user_id            BIGINT      NOT NULL,
    question_id        BIGINT      NOT NULL,
    answer             TEXT        NOT NULL,
    confidence         VARCHAR(20) NOT NULL COMMENT 'CONFIDENT, UNSURE',
    criterion_snapshot TEXT        NOT NULL COMMENT '제출 당시 O 기준',
    status             VARCHAR(20) NOT NULL COMMENT 'SUBMITTED, GRADED',
    result             CHAR(1)     NULL COMMENT 'O, X, 채점 전 NULL',
    graded_at          DATETIME(6) NULL,
    first_flag         TINYINT     NULL COMMENT '첫 풀이만 1',
    open_flag          TINYINT     NULL COMMENT '채점 전만 1',
    created_at         DATETIME(6) NOT NULL COMMENT '제출 시각',
    updated_at         DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_attempt_user_id_question_id_first_flag UNIQUE (user_id, question_id, first_flag),
    CONSTRAINT uk_attempt_user_id_question_id_open_flag UNIQUE (user_id, question_id, open_flag),
    INDEX idx_attempt_question_id_first_flag (question_id, first_flag),
    INDEX idx_attempt_user_id_created_at (user_id, created_at),
    CONSTRAINT fk_attempt_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_attempt_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE review_state (
    id                   BIGINT      NOT NULL AUTO_INCREMENT,
    user_id              BIGINT      NOT NULL,
    question_id          BIGINT      NOT NULL,
    step                 INT         NOT NULL COMMENT '0이면 초기화 상태',
    next_review_date     DATE        NOT NULL,
    last_confident_wrong BOOLEAN     NOT NULL DEFAULT FALSE,
    version              BIGINT      NOT NULL DEFAULT 0,
    created_at           DATETIME(6) NOT NULL,
    updated_at           DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_review_state_user_id_question_id UNIQUE (user_id, question_id),
    INDEX idx_review_state_user_id_next_review_date (user_id, next_review_date),
    CONSTRAINT fk_review_state_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_review_state_question FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
