package com.store.contact;

import com.store.common.ApiResponse;
import com.store.common.PagedResponse;
import com.store.config.RateLimitService;
import com.store.exception.BadRequestException;
import com.store.notification.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;

@RestController
public class ContactController {

    private final ContactMessageRepository contactRepository;
    private final RateLimitService rateLimitService;
    private final NotificationService notificationService;

    public ContactController(ContactMessageRepository contactRepository,
                             RateLimitService rateLimitService,
                             NotificationService notificationService) {
        this.contactRepository = contactRepository;
        this.rateLimitService = rateLimitService;
        this.notificationService = notificationService;
    }

    @PostMapping("/api/v1/contact")
    @Transactional
    public ResponseEntity<ApiResponse<ContactResponseDto>> submit(
            @Valid @RequestBody ContactRequest request,
            HttpServletRequest httpRequest) {
        // Honeypot spam trap
        if (request.website() != null && !request.website().isBlank()) {
            throw new BadRequestException("Automated spam submission rejected");
        }

        String ip = clientIp(httpRequest);
        rateLimitService.checkLimit("contact:submit:" + ip, 5, Duration.ofMinutes(10));

        ContactMessage entity = new ContactMessage();
        entity.setName(request.name().trim());
        entity.setEmail(request.email().trim().toLowerCase());
        entity.setPhone(request.phone().trim());
        entity.setSubject(request.subject().trim());
        entity.setMessage(request.message().trim());
        entity.setIpAddress(ip);
        entity.setStatus("NEW");
        entity = contactRepository.save(entity);

        notificationService.sendContactInquiryNotification(
                entity.getId(), entity.getName(), entity.getEmail(), entity.getPhone(),
                entity.getSubject(), entity.getMessage());

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.ok("Thank you! Your message has been received and our team will respond shortly.",
                        toDto(entity))
        );
    }

    @GetMapping("/api/v1/admin/contact-messages")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CUSTOMER_SUPPORT')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<PagedResponse<ContactResponseDto>>> listMessages(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = contactRepository.findAllByOrderByCreatedAtDesc(
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100))
        ).map(this::toDto);
        return ResponseEntity.ok(ApiResponse.ok(PagedResponse.from(result)));
    }

    private ContactResponseDto toDto(ContactMessage m) {
        return new ContactResponseDto(
                m.getId(), m.getName(), m.getEmail(), m.getPhone(),
                m.getSubject(), m.getMessage(), m.getStatus(), m.getCreatedAt()
        );
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    public record ContactRequest(
            @NotBlank(message = "Name is required")
            @Size(min = 2, max = 120, message = "Name must be between 2 and 120 characters")
            String name,

            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            @Size(max = 190)
            String email,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = "^[0-9+\\-\\s()]{10,20}$", message = "Enter a valid phone number (10-15 digits)")
            String phone,

            @NotBlank(message = "Subject is required")
            @Size(min = 3, max = 180, message = "Subject must be between 3 and 180 characters")
            String subject,

            @NotBlank(message = "Message is required")
            @Size(min = 10, max = 3000, message = "Message must be at least 10 characters")
            String message,

            String website
    ) {}

    public record ContactResponseDto(
            Long id,
            String name,
            String email,
            String phone,
            String subject,
            String message,
            String status,
            Instant createdAt
    ) {}
}
