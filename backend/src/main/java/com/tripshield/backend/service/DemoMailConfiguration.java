package com.tripshield.backend.service;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Profile("demo")
public class DemoMailConfiguration {
    public DemoMailConfiguration(Environment env) {
        if (!env.getProperty("demo.booking-email.enabled", Boolean.class, false)) return;
        String username = env.getProperty("demo.mail.username", "").trim();
        String password = env.getProperty("demo.mail.app-password", "").trim();
        String recipient = env.getProperty("demo.booking-email.to", "").trim();
        if (username.isEmpty() || password.isEmpty() || recipient.isEmpty())
            throw new IllegalStateException("Demo booking email requires demo.mail.username, demo.mail.app-password, and demo.booking-email.to in config/demo-email.properties");
        try {
            InternetAddress senderAddress = new InternetAddress(username, true);
            InternetAddress recipientAddress = new InternetAddress(recipient, true);
            senderAddress.validate();
            recipientAddress.validate();
            if (recipientAddress.getAddress().toLowerCase(java.util.Locale.ROOT).endsWith(".test"))
                throw new AddressException("A real recipient address is required");
        } catch (AddressException ex) {
            throw new IllegalStateException("Demo booking email requires valid sender and real recipient email addresses", ex);
        }
    }
}
