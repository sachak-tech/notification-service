package com.cyphorn.notification.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "notification_action")
public class NotificationAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rule_id", nullable = false)
    private NotificationRule rule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "channel_id", nullable = false)
    private NotificationChannel channel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_version_id", nullable = false)
    private NotificationTemplateVersion templateVersion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "provider_id")
    private DeliveryProvider provider;

    @Column(name = "action_code", nullable = false, length = 120)
    private String actionCode;

    @Column(name = "priority", nullable = false)
    private int priority = 100;

    @Column(name = "mandatory", nullable = false)
    private boolean mandatory = true;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "action", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<NotificationRecipient> recipients = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public NotificationRule getRule() {
        return rule;
    }

    public void setRule(NotificationRule rule) {
        this.rule = rule;
    }

    public NotificationChannel getChannel() {
        return channel;
    }

    public void setChannel(NotificationChannel channel) {
        this.channel = channel;
    }

    public NotificationTemplateVersion getTemplateVersion() {
        return templateVersion;
    }

    public void setTemplateVersion(NotificationTemplateVersion templateVersion) {
        this.templateVersion = templateVersion;
    }

    public DeliveryProvider getProvider() {
        return provider;
    }

    public void setProvider(DeliveryProvider provider) {
        this.provider = provider;
    }

    public String getActionCode() {
        return actionCode;
    }

    public void setActionCode(String actionCode) {
        this.actionCode = actionCode;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public boolean isMandatory() {
        return mandatory;
    }

    public void setMandatory(boolean mandatory) {
        this.mandatory = mandatory;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public List<NotificationRecipient> getRecipients() {
        return recipients;
    }
}
