package com.tripshield.backend.service;

import com.tripshield.backend.model.Trip;
import com.tripshield.backend.model.UserNotification;
import com.tripshield.backend.repository.UserNotificationRepository;
import com.tripshield.backend.security.UserRepository;
import org.springframework.stereotype.Service;

@Service
public class TravelerNotifications {
    private final UserNotificationRepository repository;
    private final UserRepository users;
    public TravelerNotifications(UserNotificationRepository repository, UserRepository users) { this.repository = repository; this.users = users; }
    public void add(Trip trip, String type, String message) {
        if (trip.ownerUserId == null) return;
        UserNotification notification = new UserNotification();
        notification.userId = trip.ownerUserId; notification.tripId = trip.id;
        notification.type = type; notification.message = message;
        repository.save(notification);
    }
    public void bookingRequested(Trip trip) {
        for (var coordinator : users.findByRole("COORDINATOR")) {
            bookingRequestedFor(trip, coordinator.id);
        }
    }
    public void bookingRequestedFor(Trip trip, Long userId) {
        UserNotification notification = new UserNotification();
        notification.userId = userId; notification.tripId = trip.id;
        notification.type = "BOOKING_REQUESTED";
        notification.message = trip.traveler + " requested a trip from " + trip.origin + " to " + trip.destination + ".";
        if (notification.message.length() > 500) notification.message = notification.message.substring(0, 500);
        repository.save(notification);
    }
}
