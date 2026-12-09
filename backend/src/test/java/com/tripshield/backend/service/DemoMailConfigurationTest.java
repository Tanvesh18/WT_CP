package com.tripshield.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tripshield.backend.model.NotificationOutbox;
import com.tripshield.backend.model.Trip;
import com.tripshield.backend.repository.NotificationOutboxRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.support.ResourcePropertySource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

class DemoMailConfigurationTest {
    private MockEnvironment demoEnvironment() throws Exception {
        MockEnvironment env = new MockEnvironment();
        env.getPropertySources().addLast(new ResourcePropertySource("classpath:application-demo.properties"));
        return env;
    }

    @Test
    void demoEmailDefaultsOffAndOptInMapsSeparateRecipient() throws Exception {
        MockEnvironment env = demoEnvironment();
        assertEquals("false", env.getProperty("tripshield.booking.email.enabled"));
        assertEquals("false", env.getProperty("tripshield.outbox.enabled"));
        assertEquals("true", env.getProperty("tripshield.outbox.booking-only"));
        assertEquals("smtp.gmail.com", env.getProperty("spring.mail.host"));
        assertEquals("587", env.getProperty("spring.mail.port"));
        new DemoMailConfiguration(env);

        env.setProperty("demo.booking-email.enabled", "true");
        assertThrows(IllegalStateException.class, () -> new DemoMailConfiguration(env));
        env.setProperty("demo.mail.username", "sender@gmail.com");
        env.setProperty("demo.mail.app-password", "test-password");
        env.setProperty("demo.booking-email.to", "coordinator@demo.tripshield.test");
        assertThrows(IllegalStateException.class, () -> new DemoMailConfiguration(env));
        env.setProperty("demo.booking-email.to", "recipient@example.com");
        new DemoMailConfiguration(env);
        assertEquals("true", env.getProperty("tripshield.outbox.enabled"));
        assertEquals("recipient@example.com", env.getProperty("tripshield.booking.email.to"));
        assertEquals("sender@gmail.com", env.getProperty("spring.mail.username"));
        assertEquals("test-password", env.getProperty("spring.mail.password"));
    }

    @Test
    void disabledBookingIsSkippedEvenWhenMailSettingsExist() {
        NotificationOutboxRepository outbox = mock(NotificationOutboxRepository.class);
        @SuppressWarnings("unchecked") ObjectProvider<JavaMailSender> sender = mock(ObjectProvider.class);
        EmailAlerts alerts = new EmailAlerts(outbox, sender, mock(OutboxClaims.class));
        ReflectionTestUtils.setField(alerts, "bookingEnabled", false);
        ReflectionTestUtils.setField(alerts, "bookingRecipient", "recipient@example.com");
        ReflectionTestUtils.setField(alerts, "from", "sender@gmail.com");
        Trip trip = new Trip(); trip.id = 1L;
        alerts.bookingRequested(trip);
        ArgumentCaptor<NotificationOutbox> job = ArgumentCaptor.forClass(NotificationOutbox.class);
        verify(outbox).save(job.capture());
        assertEquals("SKIPPED", job.getValue().status);
        verify(sender, never()).getIfAvailable();
    }

    @Test
    void demoWorkerSendsOnlyBookingJobsForConfiguredRecipient() {
        NotificationOutboxRepository outbox = mock(NotificationOutboxRepository.class);
        @SuppressWarnings("unchecked") ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        JavaMailSender sender = mock(JavaMailSender.class);
        OutboxClaims claims = mock(OutboxClaims.class);
        EmailAlerts alerts = new EmailAlerts(outbox, provider, claims);
        ReflectionTestUtils.setField(alerts, "bookingOnly", true);
        ReflectionTestUtils.setField(alerts, "bookingRecipient", "recipient@example.com");
        ReflectionTestUtils.setField(alerts, "from", "sender@gmail.com");
        NotificationOutbox job = new NotificationOutbox(); job.id = 42L;
        job.recipient = "recipient@example.com"; job.subject = "TripShield booking request: trip #1"; job.body = "Request";
        when(provider.getIfAvailable()).thenReturn(sender);
        when(provider.getObject()).thenReturn(sender);
        when(outbox.findTop20ByStatusInAndNextAttemptAtBeforeAndRecipientAndSubjectStartingWithOrderByNextAttemptAtAsc(
                any(), any(), eq("recipient@example.com"), eq("TripShield booking request: trip #"))).thenReturn(List.of(job));
        when(claims.claim(42L)).thenReturn(job);
        alerts.deliverDue();
        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertArrayEquals(new String[] { "recipient@example.com" }, message.getValue().getTo());
        verify(claims).complete(42L, true);
        verify(outbox, never()).findTop20ByStatusInAndNextAttemptAtBeforeOrderByNextAttemptAtAsc(any(), any());
    }
}
