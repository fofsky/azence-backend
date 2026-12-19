package com.agencecolis.payments.service;

import com.agencecolis.payments.domain.Charge;
import com.agencecolis.payments.repo.ChargeRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.NotFoundException;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.param.RefundCreateParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/**
 * Rembourse le colis sur la carte d’origine (PaymentIntent).
 * <ul>
 *   <li>{@code agency} — reverse transfer depuis le compte Connect de l’agence</li>
 *   <li>{@code azence} — solde plateforme (pas de reverse transfer)</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ParcelChargeRefundService {

    private final StripeClient stripeClient;
    private final ChargeRepository chargeRepository;

    @Transactional
    public long refundRequest(UUID requestId, long amountCents, String payer) {
        if (requestId == null) {
            throw new BadRequestException("Parcel payment not found for refund.");
        }
        if (amountCents <= 0) {
            throw new BadRequestException("Invalid refund amount.");
        }
        String normalizedPayer = normalizePayer(payer);
        if (normalizedPayer == null) {
            throw new BadRequestException("Refund payer is required.");
        }
        Charge charge = chargeRepository.findByRequestId(requestId)
                .orElseThrow(() -> new NotFoundException("Parcel payment not found for refund."));
        if (charge.hasRefund()) {
            throw new BadRequestException("This parcel payment was already refunded.");
        }
        if (!"succeeded".equalsIgnoreCase(charge.getStatus())) {
            throw new BadRequestException("Only succeeded parcel payments can be refunded.");
        }
        if (amountCents > charge.getAmountCents()) {
            throw new BadRequestException("Refund exceeds paid amount.");
        }
        String paymentIntentId = charge.getStripePaymentIntentId();
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            throw new BadRequestException("No Stripe payment is linked to this parcel.");
        }
        boolean agencyPays = "agency".equals(normalizedPayer);
        try {
            var builder = RefundCreateParams.builder()
                    .setPaymentIntent(paymentIntentId)
                    .setAmount(amountCents)
                    .setRefundApplicationFee(true);
            if (agencyPays) {
                builder.setReverseTransfer(true);
            }
            stripeClient.refunds().create(builder.build());
            charge.recordRefund(amountCents);
            return amountCents;
        } catch (StripeException ex) {
            throw new BadRequestException("Stripe refund failed: " + ex.getMessage());
        }
    }

    private static String normalizePayer(String payer) {
        if (payer == null) {
            return null;
        }
        String value = payer.trim().toLowerCase(Locale.ROOT);
        if ("agency".equals(value) || "azence".equals(value)) {
            return value;
        }
        return null;
    }
}