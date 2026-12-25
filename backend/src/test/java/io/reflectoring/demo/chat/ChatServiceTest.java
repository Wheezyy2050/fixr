package io.reflectoring.demo.chat;

import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.booking.BookingStatus;
import io.reflectoring.demo.dispute.DisputeRepository;
import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobRepository;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/*
 * Unit test for the unread-count and mark-as-read behaviour. Repositories are
 * mocked so no database is required.
 *
 * Covers the reported bug: unread messages live on threads whose jobs are
 * COMPLETED (already done), so they are reachable through Previous jobs yet
 * invisible in the default My jobs view. The count must still be reported
 * accurately per thread, and opening a thread must mark its incoming messages
 * as read.
 */
class ChatServiceTest {

    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final JobRepository jobs = mock(JobRepository.class);
    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final DisputeRepository disputes = mock(DisputeRepository.class);

    private final ChatService chat = new ChatService(conversations, messages, jobs, profiles, bookings,
            storage, disputes);

    @Test
    void listReportsUnreadCountForCompletedAndActiveJobs() {
        User me = customer(1L, "c@example.com");
        User providerUser = user(2L, "p@example.com", "The Pro");
        ProviderProfile provider = provider(10L, providerUser);

        Job completedJob = job(100L, me, JobStatus.COMPLETED, "Leaking geyser");
        Job activeJob = job(101L, me, JobStatus.BOOKED, "Blocked drain");

        Conversation completedThread = conversation(completedJob, provider);
        Conversation activeThread = conversation(activeJob, provider);

        when(conversations.findForUser(me)).thenReturn(List.of(completedThread, activeThread));
        /* The completed job still carries two unread replies. */
        when(messages.countByConversationAndSenderNotAndReadAtIsNull(completedThread, me)).thenReturn(2L);
        when(messages.countByConversationAndSenderNotAndReadAtIsNull(activeThread, me)).thenReturn(0L);
        when(messages.findFirstByConversationOrderByIdDesc(any())).thenReturn(Optional.empty());
        when(bookings.existsByJobAndProviderAndStatus(activeJob, provider, BookingStatus.ACCEPTED))
                .thenReturn(true);

        List<ChatDtos.ConversationResponse> threads = chat.list(me);

        ChatDtos.ConversationResponse completed = threads.stream()
                .filter(t -> t.jobId().equals(100L)).findFirst().orElseThrow();
        ChatDtos.ConversationResponse active = threads.stream()
                .filter(t -> t.jobId().equals(101L)).findFirst().orElseThrow();

        assertEquals(2, completed.unreadCount());
        assertEquals(JobStatus.COMPLETED, completed.jobStatus());
        assertEquals(0, active.unreadCount());
        assertEquals(JobStatus.BOOKED, active.jobStatus());
    }

    @Test
    void markReadMarksIncomingMessagesReadOnACompletedJob() {
        User me = customer(1L, "c@example.com");
        User providerUser = user(2L, "p@example.com", "The Pro");
        ProviderProfile provider = provider(10L, providerUser);
        Job completedJob = job(100L, me, JobStatus.COMPLETED, "Leaking geyser");
        Conversation thread = conversation(completedJob, provider);

        when(conversations.findById(1L)).thenReturn(Optional.of(thread));

        chat.markRead(me, 1L);

        verify(messages).markRead(same(thread), same(me), any(Instant.class));
    }

    /* ---------- fixtures ---------- */

    private static User customer(Long id, String email) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("hash");
        u.setRole(Role.CUSTOMER);
        u.setFullName("Customer");
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private static User user(Long id, String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("hash");
        u.setRole(Role.PROVIDER);
        u.setFullName(fullName);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private static ProviderProfile provider(Long id, User user) {
        ProviderProfile p = new ProviderProfile();
        p.setUser(user);
        p.setTrade(Trade.PLUMBER);
        p.setArea("Midrand");
        p.setVerified(true);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private static Job job(Long id, User customer, JobStatus status, String title) {
        Job j = new Job();
        ReflectionTestUtils.setField(j, "id", id);
        j.setCustomer(customer);
        j.setStatus(status);
        j.setTitle(title);
        return j;
    }

    private static Conversation conversation(Job job, ProviderProfile provider) {
        Conversation c = new Conversation();
        c.setJob(job);
        c.setProvider(provider);
        return c;
    }
}
