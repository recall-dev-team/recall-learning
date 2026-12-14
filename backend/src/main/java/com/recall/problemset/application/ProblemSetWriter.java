package com.recall.problemset.application;

import com.recall.problemset.domain.ProblemSet;
import com.recall.problemset.domain.ProblemSetRepository;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * meeting에 제공하는 problemset 계약: 문제집 사용 표시({@code problem_set.in_use}) (docs/CONVENTIONS.md "도메인 간 계약").
 *
 * <p>meeting이 모임을 만들거나 범위를 바꿀 때 부릅니다. 범위는 문제 단위이므로 범위에 든 문제의 문제집을 켜고,
 * 그 문제집의 문제가 어느 범위에도 남지 않았을 때만 끕니다. 어느 범위에 남았는지는 meeting만 알므로 그 판단은 부르는 쪽이 합니다
 * (docs/DOMAIN_RULES.md "문제집"). 이 계약은 받은 문제집을 그대로 켜고 끕니다.
 *
 * <p>공통 규칙: 권한은 부르는 쪽이 먼저 확인하고, 이 계약은 다시 확인하지 않습니다. 새 트랜잭션을 열지 않고
 * 부르는 쪽 트랜잭션에 참여합니다. 트랜잭션 없이 불려도 변경이 사라지지 않도록 {@code REQUIRED}로 둡니다.
 *
 * <p>없는 문제집 id는 건너뜁니다. 같은 값으로 다시 표시해도 결과가 같습니다.
 */
@Component
public class ProblemSetWriter {

    private final ProblemSetRepository problemSetRepository;

    public ProblemSetWriter(ProblemSetRepository problemSetRepository) {
        this.problemSetRepository = problemSetRepository;
    }

    /** 문제집들을 사용 중으로 표시합니다. */
    @Transactional
    public void markInUse(Collection<Long> problemSetIds) {
        forEach(problemSetIds, ProblemSet::markInUse);
    }

    /** 문제집들의 사용 중 표시를 끕니다. */
    @Transactional
    public void unmarkInUse(Collection<Long> problemSetIds) {
        forEach(problemSetIds, ProblemSet::unmarkInUse);
    }

    // 벌크 UPDATE 대신 Entity를 불러 바꾼다: 한 번에 바꾸는 문제집이 몇 개뿐이고, updated_at(JPA Auditing)이 함께 갱신되며,
    // 같은 트랜잭션에서 이미 불러온 ProblemSet과 값이 어긋나지 않는다
    private void forEach(Collection<Long> problemSetIds, Consumer<ProblemSet> change) {
        List<Long> ids = problemSetIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return;
        }
        problemSetRepository.findAllById(ids).forEach(change);
    }
}
