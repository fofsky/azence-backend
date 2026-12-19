package com.agencecolis.identity.service;

import com.agencecolis.identity.web.dto.AddressRequest;
import com.agencecolis.identity.web.dto.UpdateShipperRequest;
import com.agencecolis.identity.domain.ShipperAddress;
import com.agencecolis.identity.domain.ShipperProfile;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.ShipperAddressRepository;
import com.agencecolis.identity.repo.ShipperProfileRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ShipperService {

    private final UserRepository userRepository;
    private final ShipperProfileRepository shipperProfileRepository;
    private final ShipperAddressRepository shipperAddressRepository;

    @Transactional(readOnly = true)
    public ShipperProfileResponse profile(JwtPrincipal authUser) {
        requireShipper(authUser);
        User user = userRepository.findById(authUser.id())
                .orElseThrow(() -> new NotFoundException("Shipper not found."));
        ShipperProfile profile = shipperProfileRepository.findById(authUser.id())
                .orElseThrow(() -> new NotFoundException("Shipper profile not found."));
        ShipperAddress address = shipperAddressRepository.findById(authUser.id()).orElse(null);
        return toResponse(user, profile, address);
    }

    @Transactional
    public ShipperProfileResponse updateProfile(JwtPrincipal authUser, UpdateShipperRequest request) {
        requireShipper(authUser);
        User user = userRepository.findById(authUser.id())
                .orElseThrow(() -> new NotFoundException("Shipper not found."));
        ShipperProfile profile = shipperProfileRepository.findById(authUser.id())
                .orElseThrow(() -> new NotFoundException("Shipper profile not found."));
        user.setPhone(request.phone());
        profile.update(request.firstName(), request.lastName(), request.avatarKey());
        ShipperAddress address = shipperAddressRepository.findById(authUser.id()).orElse(null);
        return toResponse(user, profile, address);
    }

    @Transactional
    public ShipperProfileResponse updateAddress(JwtPrincipal authUser, AddressRequest request) {
        requireShipper(authUser);
        User user = userRepository.findById(authUser.id())
                .orElseThrow(() -> new NotFoundException("Shipper not found."));
        ShipperProfile profile = shipperProfileRepository.findById(authUser.id())
                .orElseThrow(() -> new NotFoundException("Shipper profile not found."));
        ShipperAddress address = shipperAddressRepository.findById(authUser.id())
                .orElseGet(() -> new ShipperAddress(authUser.id(), request.street(), request.city(), request.state(), request.zip()));
        address.update(request.street(), request.city(), request.state(), request.zip());
        shipperAddressRepository.save(address);
        return toResponse(user, profile, address);
    }

    private static void requireShipper(JwtPrincipal authUser) {
        if (authUser.role() != Role.SHIPPER) {
            throw new ForbiddenException("Shipper role required.");
        }
    }

    private static ShipperProfileResponse toResponse(User user, ShipperProfile profile, ShipperAddress address) {
        AddressResponse addressResponse = address == null ? null : new AddressResponse(
                address.getStreet(), address.getCity(), address.getState(), address.getZip()
        );
        return new ShipperProfileResponse(
                user.getId(),
                user.getEmail(),
                profile.getFirstName(),
                profile.getLastName(),
                user.getPhoneCountryIso(),
                user.getPhone(),
                profile.getAvatarKey(),
                addressResponse
        );
    }

    public record AddressResponse(String street, String city, String state, String zip) {
    }

    public record ShipperProfileResponse(
            java.util.UUID id,
            String email,
            String firstName,
            String lastName,
            String phoneCountryIso,
            String phone,
            String avatarKey,
            AddressResponse address
    ) {
    }
}
