package io.reflectoring.demo.chat;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByJobAndProvider(Job job, ProviderProfile provider);

    @Query("select c from Conversation c where c.job.customer = :user or c.provider.user = :user order by c.id desc")
    List<Conversation> findForUser(@Param("user") User user);
}
