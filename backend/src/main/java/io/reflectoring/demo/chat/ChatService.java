package io.reflectoring.demo.chat;

import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.booking.BookingStatus;
import io.reflectoring.demo.dispute.DisputeRepository;
import io.reflectoring.demo.dispute.DisputeStatus;
import io.reflectoring.demo.chat.ChatDtos.ConversationResponse;
import io.reflectoring.demo.chat.ChatDtos.MessagePage;
import io.reflectoring.demo.chat.ChatDtos.MessageResponse;
import io.reflectoring.demo.email.EmailDispatcher;
import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobRepository;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.user.AdminAuthority;
import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class ChatService {

    private static final int MAX_FILES = 3;
    private static final int MAX_BODY = 2000;

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final JobRepository jobs;
    private final ProviderProfileRepository profiles;
    private final BookingRepository bookings;
    private final FileStorageService storage;
    private final DisputeRepository disputes;

    /* Batch E9: best-effort transactional email (field-injected so existing
     * unit-test constructors keep compiling). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private EmailDispatcher emails;

    public ChatService(ConversationRepository conversations, MessageRepository messages,
                       JobRepository jobs, ProviderProfileRepository profiles,
                       BookingRepository bookings, FileStorageService storage,
                       DisputeRepository disputes) {
        this.conversations = conversations;
        this.messages = messages;
        this.jobs = jobs;
        this.profiles = profiles;
        this.bookings = bookings;
        this.storage = storage;
        this.disputes = disputes;
    }

    /* Finds or creates the chat for one job and one provider. */
    @Transactional
    public ConversationResponse open(User me, Long jobId, Long providerId) {
        Job job = jobs.findById(jobId).orElseThrow(this::notFound);

        ProviderProfile provider;
        if (job.getCustomer().getId().equals(me.getId())) {
            if (providerId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a provider");
            }
            provider = profiles.findById(providerId).orElseThrow(this::notFound);
        } else {
            provider = profiles.findByUser(me).orElseThrow(this::notFound);
        }

        Conversation conversation = conversations.findByJobAndProvider(job, provider).orElse(null);
        if (conversation == null) {
            boolean hasRequest = bookings.existsByJobAndProviderAndStatusIn(
                    job, provider, List.of(BookingStatus.PENDING, BookingStatus.ACCEPTED));
            if (!hasRequest) {
                throw notFound();
            }
            Conversation created = new Conversation();
            created.setJob(job);
            created.setProvider(provider);
            conversation = conversations.save(created);
        }
        return summary(conversation, me);
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> list(User me) {
        return conversations.findForUser(me).stream().map(c -> summary(c, me)).toList();
    }

    /* Newest messages first by cursor, returned oldest to newest. */
    @Transactional(readOnly = true)
    public MessagePage history(User me, Long conversationId, Long before, int size) {
        Conversation c = requireParticipant(me, conversationId);
        int limit = Math.min(Math.max(size, 1), 50);
        long cursor = before == null ? Long.MAX_VALUE : before;

        List<Message> rows = new ArrayList<>(
                messages.findByConversationAndIdLessThanOrderByIdDesc(c, cursor, PageRequest.of(0, limit + 1)));
        boolean hasMore = rows.size() > limit;
        if (hasMore) {
            rows = new ArrayList<>(rows.subList(0, limit));
        }
        Collections.reverse(rows);
        return page(c, me, rows, hasMore);
    }

    /* For polling: everything newer than the last message the client has. */
    @Transactional(readOnly = true)
    public MessagePage since(User me, Long conversationId, Long after) {
        Conversation c = requireParticipant(me, conversationId);
        List<Message> rows = messages.findByConversationAndIdGreaterThanOrderByIdAsc(
                c, after, PageRequest.of(0, 100));
        return page(c, me, rows, false);
    }

    @Transactional
    public MessageResponse send(User me, Long conversationId, String body, List<MultipartFile> files) {
        Conversation c = requireParticipant(me, conversationId);
        if (!canSend(c)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This chat is read-only");
        }

        String text = body == null ? "" : body.trim();
        List<MultipartFile> uploads = files == null
                ? List.of()
                : files.stream().filter(f -> !f.isEmpty()).toList();

        if (text.isEmpty() && uploads.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Write a message or add a photo");
        }
        if (text.length() > MAX_BODY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message is too long");
        }
        if (uploads.size() > MAX_FILES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Send up to 3 photos at a time");
        }

        Message message = new Message();
        message.setConversation(c);
        message.setSender(me);
        message.setBody(text.isEmpty() ? null : text);
        if (!uploads.isEmpty()) {
            message.getAttachments().addAll(storage.storeAll(uploads));
        }
        MessageResponse response = toMessage(messages.save(message), me);
        emailOtherParticipant(c, me);
        return response;
    }

    @Transactional
    public void markRead(User me, Long conversationId) {
        Conversation c = requireParticipant(me, conversationId);
        messages.markRead(c, me, Instant.now());
    }

    /* Only the job's customer and the chat's provider get in. Everyone else sees a 404,
     * except an admin reading a disputed job's thread. */
    /*
     * Best-effort transactional email to the other chat participant. Never
     * throws: email is fire-and-forget so a chat send can never fail.
     */
    private void emailOtherParticipant(Conversation c, User sender) {
        if (emails == null) return;
        User recipient;
        boolean senderIsCustomer = c.getJob().getCustomer().getId().equals(sender.getId());
        if (senderIsCustomer) {
            recipient = c.getProvider() == null ? null : c.getProvider().getUser();
        } else {
            recipient = c.getJob().getCustomer();
        }
        if (recipient == null || recipient.getEmail() == null
                || recipient.getId().equals(sender.getId())) {
            return;
        }
        try {
            emails.chatMessage(recipient.getEmail(), sender.getFullName(), c.getJob().getTitle());
        } catch (RuntimeException e) {
            /* Email must never break the chat send. */
        }
    }

    private Conversation requireParticipant(User me, Long conversationId) {
        Conversation c = conversations.findById(conversationId).orElseThrow(this::notFound);
        boolean isCustomer = c.getJob().getCustomer().getId().equals(me.getId());
        boolean isProvider = c.getProvider().getUser().getId().equals(me.getId());
        boolean isAdmin = AdminAuthority.isAdmin(me)
                && disputes.existsByBookingJobAndStatusIn(c.getJob(),
                        List.of(DisputeStatus.OPEN, DisputeStatus.UNDER_REVIEW, DisputeStatus.RESOLVED));
        if (!isCustomer && !isProvider && !isAdmin) {
            throw notFound();
        }
        return c;
    }

    private boolean canSend(Conversation c) {
        Job job = c.getJob();
        if (job.getStatus() == JobStatus.OPEN) {
            return bookings.existsByJobAndProviderAndStatusIn(
                    job, c.getProvider(), List.of(BookingStatus.PENDING, BookingStatus.ACCEPTED));
        }
        if (job.getStatus() == JobStatus.BOOKED) {
            return bookings.existsByJobAndProviderAndStatus(job, c.getProvider(), BookingStatus.ACCEPTED);
        }
        return false;
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found");
    }

    private MessagePage page(Conversation c, User me, List<Message> rows, boolean hasMore) {
        return new MessagePage(
                rows.stream().map(m -> toMessage(m, me)).toList(),
                hasMore,
                messages.maxReadId(c, me));
    }

    private ConversationResponse summary(Conversation c, User me) {
        boolean asCustomer = c.getJob().getCustomer().getId().equals(me.getId());
        Message last = messages.findFirstByConversationOrderByIdDesc(c).orElse(null);

        return new ConversationResponse(
                c.getId(),
                c.getJob().getId(),
                c.getJob().getTitle(),
                c.getJob().getStatus(),
                c.getProvider().getId(),
                asCustomer ? c.getProvider().getUser().getFullName() : c.getJob().getCustomer().getFullName(),
                asCustomer && c.getProvider().isVerified(),
                canSend(c),
                messages.countByConversationAndSenderNotAndReadAtIsNull(c, me),
                last == null ? null : preview(last),
                last == null ? null : last.getCreatedAt());
    }

    private String preview(Message m) {
        String text = m.getBody() != null ? m.getBody() : "Photo";
        return text.length() > 80 ? text.substring(0, 80) + "..." : text;
    }

    private MessageResponse toMessage(Message m, User me) {
        return new MessageResponse(
                m.getId(),
                m.getConversation().getId(),
                m.getSender().getId(),
                m.getSender().getId().equals(me.getId()),
                m.getBody(),
                m.getAttachments().stream().map(name -> "/api/images/" + name).toList(),
                m.getCreatedAt());
    }
}
