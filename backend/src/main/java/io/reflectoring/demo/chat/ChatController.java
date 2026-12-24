package io.reflectoring.demo.chat;

import io.reflectoring.demo.chat.ChatDtos.ConversationResponse;
import io.reflectoring.demo.chat.ChatDtos.MessagePage;
import io.reflectoring.demo.chat.ChatDtos.MessageResponse;
import io.reflectoring.demo.chat.ChatDtos.OpenRequest;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ChatController {

    private final ChatService chat;
    private final UserRepository users;

    public ChatController(ChatService chat, UserRepository users) {
        this.chat = chat;
        this.users = users;
    }

    @PostMapping
    public ConversationResponse open(@AuthenticationPrincipal Jwt jwt,
                                     @Valid @RequestBody OpenRequest request) {
        return chat.open(currentUser(jwt), request.jobId(), request.providerId());
    }

    @GetMapping
    public List<ConversationResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return chat.list(currentUser(jwt));
    }

    @GetMapping("/{id}/messages")
    public MessagePage messages(@AuthenticationPrincipal Jwt jwt,
                                @PathVariable Long id,
                                @RequestParam(required = false) Long before,
                                @RequestParam(required = false) Long after,
                                @RequestParam(defaultValue = "30") int size) {
        User me = currentUser(jwt);
        return after != null ? chat.since(me, id, after) : chat.history(me, id, before, size);
    }

    @PostMapping(value = "/{id}/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse send(@AuthenticationPrincipal Jwt jwt,
                                @PathVariable Long id,
                                @RequestParam(value = "body", required = false) String body,
                                @RequestParam(value = "files", required = false) List<MultipartFile> files) {
        return chat.send(currentUser(jwt), id, body, files);
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        chat.markRead(currentUser(jwt), id);
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }
}
