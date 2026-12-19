package com.agencecolis.identity;

import com.agencecolis.identity.domain.ShipperAddress;
import com.agencecolis.identity.domain.ShipperProfile;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.ShipperAddressRepository;
import com.agencecolis.identity.repo.ShipperProfileRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ShipperDirectory {

    private static final Map<String, String> COUNTRIES = Map.ofEntries(
            Map.entry("US", "États-Unis"),
            Map.entry("SN", "Sénégal"),
            Map.entry("ML", "Mali"),
            Map.entry("GN", "Guinée"),
            Map.entry("CI", "Côte d’Ivoire"),
            Map.entry("GH", "Ghana"),
            Map.entry("NG", "Nigeria"),
            Map.entry("MA", "Maroc"),
            Map.entry("FR", "France"),
            Map.entry("CA", "Canada")
    );

    private final UserRepository userRepository;
    private final ShipperProfileRepository profileRepository;
    private final ShipperAddressRepository addressRepository;

    @Transactional(readOnly = true)
    public List<Card> list() {
        Map<UUID, ShipperProfile> profiles = profileRepository.findAll().stream()
                .collect(Collectors.toMap(ShipperProfile::getUserId, Function.identity()));
        Map<UUID, ShipperAddress> addresses = addressRepository.findAll().stream()
                .collect(Collectors.toMap(ShipperAddress::getUserId, Function.identity()));
        return userRepository.findByRole(Role.SHIPPER).stream()
                .map(user -> toCard(user, profiles.get(user.getId()), addresses.get(user.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Card require(UUID userId) {
        User user = userRepository.findById(userId)
                .filter(item -> item.getRole() == Role.SHIPPER)
                .orElseThrow(() -> new NotFoundException("Shipper not found."));
        return toCard(
                user,
                profileRepository.findById(userId).orElse(null),
                addressRepository.findById(userId).orElse(null)
        );
    }

    @Transactional
    public void setSuspended(UUID userId, boolean suspended, String reason) {
        ShipperProfile profile = profileRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Shipper profile not found."));
        if (suspended) {
            if (reason == null || reason.isBlank()) {
                throw new BadRequestException("Suspension reason is required.");
            }
            profile.suspend(reason);
        } else {
            profile.reactivate();
        }
    }

    private static String countryName(String iso) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        String code = iso.trim().toUpperCase(Locale.ROOT);
        return COUNTRIES.getOrDefault(code, code);
    }

    private static Card toCard(User user, ShipperProfile profile, ShipperAddress address) {
        String first = profile == null ? "" : profile.getFirstName();
        String last = profile == null ? "" : profile.getLastName();
        String fullName = (first + " " + last).trim();
        if (fullName.isBlank()) {
            fullName = user.getEmail();
        }
        return new Card(
                user.getId(),
                fullName,
                user.getEmail(),
                user.getPhone() == null ? "" : user.getPhone(),
                address == null ? "" : address.getCity(),
                countryName(user.getPhoneCountryIso()),
                profile != null && profile.isSuspended(),
                profile == null ? null : profile.getSuspensionReason()
        );
    }

    public record Card(
            UUID id,
            String fullName,
            String email,
            String phone,
            String city,
            String country,
            boolean suspended,
            String suspensionReason
    ) {
    }
}
