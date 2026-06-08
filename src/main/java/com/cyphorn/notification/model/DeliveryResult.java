package com.cyphorn.notification.model;

public record DeliveryResult(
        boolean success,
        String providerResponse,
        String errorMessage,
        DeliveryFailureType failureType
) {

    public static DeliveryResult success(String providerResponse) {
        return new DeliveryResult(true, providerResponse, null, null);
    }

    public static DeliveryResult failure(String errorMessage) {
        return transientFailure(errorMessage);
    }

    public static DeliveryResult transientFailure(String errorMessage) {
        return new DeliveryResult(false, null, errorMessage, DeliveryFailureType.TRANSIENT);
    }

    public static DeliveryResult permanentFailure(String errorMessage) {
        return new DeliveryResult(false, null, errorMessage, DeliveryFailureType.PERMANENT);
    }

    public boolean retryableFailure() {
        return !success && failureType == DeliveryFailureType.TRANSIENT;
    }
}
