package com.recall.meeting.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 정답률, 토론 후보 사유, 후보 참여 조건입니다 (docs/DOMAIN_RULES.md "토론과 모임 완료").
 *
 * <p>경계값은 실제 사용 데이터로 조정할 시작값이라 여기 한 곳에 둡니다. 정답률이 낮음은 갈림의 하한 미만이라
 * {@link #SPLIT_LOWER}를 바꾸면 {@link CandidateReason#LOW_CORRECT_RATE}도 함께 바뀝니다. 두 사유 사이에 빈 구간이 생기지
 * 않게 하려는 것입니다.
 */
public final class DiscussionRule {

    /** 갈림의 하한(포함). 이보다 낮으면 정답률이 낮음입니다. */
    static final double SPLIT_LOWER = 0.3;
    /** 갈림의 상한(포함). */
    static final double SPLIT_UPPER = 0.7;
    /** 후보가 되는 최소 첫 풀이 인원. */
    static final int MIN_FIRST_ATTEMPTS = 2;

    private DiscussionRule() {
    }

    /** {@code oCount ÷ firstAttempts}. 첫 풀이가 없으면 0입니다. */
    public static double correctRate(int firstAttempts, int oCount) {
        return firstAttempts == 0 ? 0 : (double) oCount / firstAttempts;
    }

    /** 첫 풀이가 없는 문제는 사유가 없습니다. 확신 오답은 정답률 사유와 함께 붙을 수 있고, 갈림과 낮음은 함께 붙지 않습니다. */
    public static List<CandidateReason> reasons(int firstAttempts, double correctRate, int confidentWrong) {
        List<CandidateReason> reasons = new ArrayList<>();
        if (confidentWrong >= 1) {
            reasons.add(CandidateReason.CONFIDENT_WRONG);
        }
        if (firstAttempts > 0) {
            if (correctRate < SPLIT_LOWER) {
                reasons.add(CandidateReason.LOW_CORRECT_RATE);
            } else if (correctRate <= SPLIT_UPPER) {
                reasons.add(CandidateReason.SPLIT);
            }
        }
        return reasons;
    }

    /**
     * 후보 참여 조건: 첫 풀이 인원이 참여자의 절반 이상이면서 2명 이상.
     *
     * @param participants 활동 중인 구성원 중 이번 범위의 첫 풀이를 하나 이상 채점까지 마친 사람 수
     */
    public static boolean isCandidate(int firstAttempts, int participants) {
        return firstAttempts >= MIN_FIRST_ATTEMPTS && firstAttempts * 2 >= participants;
    }
}
