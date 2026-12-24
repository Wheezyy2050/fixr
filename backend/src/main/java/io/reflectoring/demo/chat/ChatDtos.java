package io.reflectoring.demo.chat;

import io.reflectoring.demo.job.JobStatus;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record OpenRequest(@NotNull Long jobId, Long providerId) {
    }

    public record ConversationResponse(
            Long id,
            Long jobId,
            String jobTitle,
            JobStatus jobStatus,
            Long providerId,
            String otherPartyName,
            boolean otherPartyVerified,
            boolean canSend,
            long unreadCount,
            String lastMessagePreview,
            Instant lastMessageAt) {
    }

    public record MessageResponse(
            Long id,
            Long conversationId,
            Long senderId,
            boolean mine,
            String body,
            List<String> attachmentUrls,
            Instant createdAt) {
    }

    /* readUpTo: the newest of my messages that the other person has read. */
    public record MessagePage(List<MessageResponse> items, boolean hasMore, Long readUpTo) {
    }
}
