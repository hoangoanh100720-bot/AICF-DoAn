package vn.aicf.mobile.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.ChatMessage;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findByUserIdOrderByIdDesc(Long userId, Pageable page);

    @Modifying
    @Query("DELETE FROM ChatMessage m WHERE m.user.id = :userId")
    int deleteAllOfUser(@Param("userId") Long userId);
}
