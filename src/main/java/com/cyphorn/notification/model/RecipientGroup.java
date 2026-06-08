package com.cyphorn.notification.model;

import java.util.ArrayList;
import java.util.List;

public class RecipientGroup {

    private final List<String> to = new ArrayList<>();
    private final List<String> cc = new ArrayList<>();
    private final List<String> bcc = new ArrayList<>();
    private final List<String> replyTo = new ArrayList<>();

    public List<String> getTo() {
        return to;
    }

    public List<String> getCc() {
        return cc;
    }

    public List<String> getBcc() {
        return bcc;
    }

    public List<String> getReplyTo() {
        return replyTo;
    }
}
