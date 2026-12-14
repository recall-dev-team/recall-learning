package com.recall.user.application;

import com.recall.user.domain.User;
import com.recall.user.domain.UserRepository;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * 다른 도메인에 제공하는 user 계약: 닉네임 조회 (docs/CONVENTIONS.md "도메인 간 계약").
 *
 * <p>study(구성원 목록), problemset(보관함 {@code uploaderNickname}), meeting(학습 현황 {@code members[].nickname})이 부릅니다.
 *
 * <p>공통 규칙: 권한은 부르는 쪽이 먼저 확인하고, 이 계약은 다시 확인하지 않습니다. 새 트랜잭션을 열지 않고
 * 부르는 쪽 트랜잭션에 참여합니다. 결과가 없으면 예외 대신 빈 결과를 돌려줍니다.
 */
@Component
public class UserProfileReader {

    private final UserRepository userRepository;

    public UserProfileReader(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** userId → 닉네임. 없는 id는 결과에서 빠집니다. */
    public Map<Long, String> nicknames(Collection<Long> userIds) {
        var ids = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> result = new LinkedHashMap<>();
        for (User user : userRepository.findAllById(ids)) {
            result.put(user.getId(), user.getNickname());
        }
        return result;
    }
}
