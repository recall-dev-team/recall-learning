package com.recall.user.domain;

import java.util.List;
import java.util.Optional;

public interface UserRepository {

    User save(User user);

    Optional<User> findById(Long id);

    /**
     * 사용자 행을 쓰기 잠금({@code SELECT ... FOR UPDATE})으로 읽습니다. 트랜잭션이 끝날 때까지 같은 사용자를 이 메서드로 읽는
     * 다른 트랜잭션은 기다립니다. 같은 사용자의 동시 로그인을 한 줄로 세울 때 씁니다.
     */
    Optional<User> findByIdForUpdate(Long id);

    List<User> findAllById(Iterable<Long> ids);

    Optional<User> findByProviderAndProviderId(Provider provider, String providerId);
}
