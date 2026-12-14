package com.recall.user.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.recall.TestcontainersConfiguration;
import com.recall.user.domain.Provider;
import com.recall.user.domain.User;
import com.recall.user.domain.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * 닉네임 조회 계약과 User Entity 매핑(V1의 {@code users} 테이블)을 확인합니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class UserProfileReaderTest {

    @Autowired
    private UserProfileReader userProfileReader;

    @Autowired
    private UserRepository userRepository;

    @Test
    void nicknamesReturnsNicknamesAndSkipsMissingIds() {
        User jiwoo = save("지우");
        User junho = save("준호");
        long missingId = Long.MAX_VALUE;

        var nicknames = userProfileReader.nicknames(List.of(jiwoo.getId(), junho.getId(), missingId));

        assertThat(nicknames)
                .containsEntry(jiwoo.getId(), "지우")
                .containsEntry(junho.getId(), "준호")
                .doesNotContainKey(missingId)
                .hasSize(2);
    }

    @Test
    void nicknamesOfNoIdsIsEmpty() {
        assertThat(userProfileReader.nicknames(List.of())).isEmpty();
    }

    @Test
    void userIsFoundByProviderAndProviderId() {
        User saved = save("지우");

        var found = userRepository.findByProviderAndProviderId(Provider.GOOGLE, saved.getProviderId());

        assertThat(found).get().extracting(User::getId).isEqualTo(saved.getId());
        assertThat(found.get().getCreatedAt()).isNotNull();
    }

    private User save(String nickname) {
        return userRepository.save(User.create(Provider.GOOGLE, UUID.randomUUID().toString(), null, nickname,
                LocalDateTime.of(2026, 12, 11, 10, 0)));
    }
}
