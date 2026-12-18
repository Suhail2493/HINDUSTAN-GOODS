package com.store.customer;

import com.store.audit.AuditLogService;
import com.store.auth.AuthDtos;
import com.store.auth.AuthService;
import com.store.auth.RefreshTokenRepository;
import com.store.common.PagedResponse;
import com.store.exception.BadRequestException;
import com.store.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CustomerService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final AddressRepository addressRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditLogService auditLogService;

    public CustomerService(UserRepository userRepository,
                           RoleRepository roleRepository,
                           AddressRepository addressRepository,
                           RefreshTokenRepository refreshTokenRepository,
                           AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.addressRepository = addressRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserDto getProfile(Long userId) {
        User user = findUser(userId);
        return AuthService.toUserDto(user);
    }

    @Transactional
    public AuthDtos.UserDto updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findUser(userId);
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setPhone(request.phone() != null ? request.phone().trim() : null);
        return AuthService.toUserDto(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public List<AddressDto> listAddresses(Long userId) {
        return addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId)
                .stream()
                .map(this::toAddressDto)
                .toList();
    }

    @Transactional
    public AddressDto createAddress(Long userId, AddressRequest request) {
        User user = findUser(userId);
        List<Address> existing = addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId);
        boolean shouldBeDefault = request.isDefault() || existing.isEmpty();

        if (shouldBeDefault) {
            existing.forEach(a -> a.setDefault(false));
            addressRepository.saveAll(existing);
        }

        Address address = new Address();
        address.setUser(user);
        applyAddressFields(address, request);
        address.setDefault(shouldBeDefault);

        return toAddressDto(addressRepository.save(address));
    }

    @Transactional
    public AddressDto updateAddress(Long userId, Long addressId, AddressRequest request) {
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found"));

        if (request.isDefault() && !address.isDefault()) {
            List<Address> existing = addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId);
            existing.forEach(a -> a.setDefault(false));
            addressRepository.saveAll(existing);
            address.setDefault(true);
        }

        applyAddressFields(address, request);
        return toAddressDto(addressRepository.save(address));
    }

    @Transactional
    public void deleteAddress(Long userId, Long addressId) {
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found"));
        boolean wasDefault = address.isDefault();
        addressRepository.delete(address);

        if (wasDefault) {
            addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId)
                    .stream()
                    .findFirst()
                    .ifPresent(first -> {
                        first.setDefault(true);
                        addressRepository.save(first);
                    });
        }
    }

    @Transactional(readOnly = true)
    public PagedResponse<AuthDtos.UserDto> searchCustomers(String query, Pageable pageable) {
        Page<AuthDtos.UserDto> page = userRepository.searchUsers(query, pageable)
                .map(AuthService::toUserDto);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public AdminCustomerDetailDto getCustomerDetail(Long userId) {
        User user = findUser(userId);
        List<AddressDto> addresses = listAddresses(userId);
        return new AdminCustomerDetailDto(AuthService.toUserDto(user), user.getLastLoginAt(), addresses);
    }

    @Transactional
    public AuthDtos.UserDto setAccountEnabled(Long targetUserId, boolean enabled) {
        User user = findUser(targetUserId);
        boolean isSuperAdmin = user.getRoles().stream()
                .anyMatch(r -> r.getName() == RoleName.SUPER_ADMIN);
        if (isSuperAdmin && !enabled) {
            throw new BadRequestException("Cannot disable a SUPER_ADMIN account");
        }
        user.setEnabled(enabled);
        user = userRepository.save(user);
        if (!enabled) {
            refreshTokenRepository.revokeAllForUser(targetUserId);
        }
        auditLogService.record(enabled ? "USER_ENABLED" : "USER_DISABLED",
                "User", targetUserId.toString(), Map.of("email", user.getEmail()));
        return AuthService.toUserDto(user);
    }

    @Transactional
    public AuthDtos.UserDto updateRoles(Long targetUserId, Set<RoleName> roleNames) {
        if (roleNames == null || roleNames.isEmpty()) {
            throw new BadRequestException("At least one role must be assigned");
        }
        User user = findUser(targetUserId);
        Set<Role> newRoles = new HashSet<>();
        for (RoleName rn : roleNames) {
            Role role = roleRepository.findByName(rn)
                    .orElseThrow(() -> new BadRequestException("Unknown role: " + rn));
            newRoles.add(role);
        }
        user.setRoles(newRoles);
        user = userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(targetUserId);

        auditLogService.record("USER_ROLES_UPDATED", "User", targetUserId.toString(),
                Map.of("roles", roleNames.stream().map(Enum::name).toList()));
        return AuthService.toUserDto(user);
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private void applyAddressFields(Address address, AddressRequest req) {
        address.setLabel(req.label() != null && !req.label().isBlank() ? req.label().trim() : "Home");
        address.setFullName(req.fullName().trim());
        address.setPhone(req.phone().trim());
        address.setAddressLine1(req.addressLine1().trim());
        address.setAddressLine2(req.addressLine2() != null ? req.addressLine2().trim() : null);
        address.setCity(req.city().trim());
        address.setState(req.state().trim());
        address.setPostalCode(req.postalCode().trim());
        address.setCountry(req.country() != null && !req.country().isBlank() ? req.country().trim() : "India");
    }

    private AddressDto toAddressDto(Address a) {
        return new AddressDto(
                a.getId(),
                a.getLabel(),
                a.getFullName(),
                a.getPhone(),
                a.getAddressLine1(),
                a.getAddressLine2(),
                a.getCity(),
                a.getState(),
                a.getPostalCode(),
                a.getCountry(),
                a.isDefault()
        );
    }

    public record UpdateProfileRequest(
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String lastName,
            @Size(max = 30) String phone
    ) {}

    public record AddressRequest(
            @Size(max = 50) String label,
            @NotBlank @Size(max = 160) String fullName,
            @NotBlank @Size(max = 30) String phone,
            @NotBlank @Size(max = 255) String addressLine1,
            @Size(max = 255) String addressLine2,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 20) String postalCode,
            @Size(max = 80) String country,
            boolean isDefault
    ) {}

    public record AddressDto(
            Long id,
            String label,
            String fullName,
            String phone,
            String addressLine1,
            String addressLine2,
            String city,
            String state,
            String postalCode,
            String country,
            boolean isDefault
    ) {}

    public record AdminCustomerDetailDto(
            AuthDtos.UserDto user,
            Instant lastLoginAt,
            List<AddressDto> addresses
    ) {}
}
