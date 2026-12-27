package com.AccioJob.krikBuzz.chat;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.AccioJob.krikBuzz.Auth.CustomUserDetails;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/matches/{matchId}/chat")
public class FanChatController {
    private final FanChatPublicationRepository publications;
    private final MatchRepository matches;
    private final FanChatService service;
    private final ChatModerator moderator;

    public FanChatController(FanChatPublicationRepository publications, MatchRepository matches, FanChatService service, ChatModerator moderator) {
        this.publications = publications;
        this.matches = matches;
        this.service = service;
        this.moderator = moderator;
    }

    public record SendMessage(@JsonAlias("text") @NotBlank @Size(max = 500) String content) {}
    public record Message(Long id, Long userId, String name, String content, Instant createdAt) {
        static Message from(FanChatPublication publication) {
            var m = publication.getMessage();
            return new Message(publication.getId(), m.getUserId(), m.getSenderName(), m.getContent(), m.getCreatedAt());
        }
    }

    private void checkMatch(String matchId) {
        if (!matches.existsById(matchId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
    }

    @GetMapping
    public List<Message> history(@PathVariable String matchId, @RequestParam(required = false) Long after,
            @AuthenticationPrincipal CustomUserDetails principal) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        checkMatch(matchId);
        if (after != null && after < 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
        List<FanChatPublication> result;
        if (after == null) {
            result = new ArrayList<>(publications.findByMatchIdOrderByIdDesc(matchId, PageRequest.of(0, 50)));
            java.util.Collections.reverse(result);
        } else {
            result = publications.findByMatchIdAndIdGreaterThanOrderByIdAsc(matchId, after, PageRequest.of(0, 100));
        }
        return result.stream().map(Message::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Message send(@PathVariable String matchId, @Valid @RequestBody SendMessage request,
            @AuthenticationPrincipal CustomUserDetails principal) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        checkMatch(matchId);
        var user = principal.getUser();
        var message = service.reserve(matchId, user.getId(), user.getName(), request.content().trim());
        ModerationState decision = moderator.review(message.getContent());
        var publication = service.decide(message.getId(), decision);
        if (decision == ModerationState.BLOCKED)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Please avoid foul or abusive language. Your message was not posted.");
        if (decision != ModerationState.APPROVED)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Message was not posted. Please avoid foul or abusive language.");
        return Message.from(publication);
    }
}
