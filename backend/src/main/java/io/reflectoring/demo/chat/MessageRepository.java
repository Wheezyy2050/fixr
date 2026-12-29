package io.reflectoring.demo.chat;

import io.reflectoring.demo.user.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    List<Message> findBySender(User sender);

    List<Message> findByConversationAndIdLessThanOrderByIdDesc(Conversation conversation, Long before, Pageable pageable);

    List<Message> findByConversationAndIdGreaterThanOrderByIdAsc(Conversation conversation, Long after, Pageable pageable);

    Optional<Message> findFirstByConversationOrderByIdDesc(Conversation conversation);

    long countByConversationAndSenderNotAndReadAtIsNull(Conversation conversation, User sender);

    @Query("select max(m.id) from Message m where m.conversation = :conversation and m.sender = :me and m.readAt is not null")
    Long maxReadId(@Param("conversation") Conversation conversation, @Param("me") User me);

    @Modifying
    @Query("update Message m set m.readAt = :now where m.conversation = :conversation and m.sender <> :me and m.readAt is null")
    int markRead(@Param("conversation") Conversation conversation, @Param("me") User me, @Param("now") Instant now);
}
