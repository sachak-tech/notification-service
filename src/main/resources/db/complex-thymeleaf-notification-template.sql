-- Complex Thymeleaf notification template sample.
-- This script is intended for PostgreSQL after Hibernate has created the schema.
--
-- Expected event payload shape:
-- {
--   "eventType": "CASE_RISK_ESCALATED",
--   "caseId": "CASE-2001",
--   "caseType": "COVENANT",
--   "status": "ESCALATED",
--   "riskRating": "HIGH",
--   "assignedToName": "John",
--   "assignedToEmail": "john@example.com",
--   "riskOwnerEmail": "risk-owner@example.com",
--   "slaDueAt": "2026-06-03 18:00 IST",
--   "overdue": true,
--   "portalUrl": "https://case-portal.local/cases/CASE-2001",
--   "riskItems": [
--     {"name": "Financial covenant breach", "severity": "High", "detail": "DSCR below threshold"},
--     {"name": "Missing documents", "severity": "Medium", "detail": "Latest audited statement pending"}
--   ],
--   "requiredActions": ["Review covenant waiver", "Upload financial statements", "Add manager comment"]
-- }

begin;

insert into notification_event_type (event_code, description, active)
select 'CASE_RISK_ESCALATED', 'Case risk escalation event for operational and compliance follow-up', true
where not exists (
    select 1
    from notification_event_type
    where event_code = 'CASE_RISK_ESCALATED'
);

insert into notification_channel (channel_code, active)
select 'EMAIL', true
where not exists (
    select 1
    from notification_channel
    where channel_code = 'EMAIL'
);

insert into delivery_provider (channel_id, provider_code, provider_name, priority, active)
select c.id, 'SMTP_MAILPIT', 'Mailpit SMTP Provider', 10, true
from notification_channel c
where c.channel_code = 'EMAIL'
  and not exists (
      select 1
      from delivery_provider p
      where p.channel_id = c.id
        and p.provider_code = 'SMTP_MAILPIT'
  );

insert into notification_template (template_code, template_name, channel_id, active)
select 'CASE_RISK_ESCALATION_EMAIL', 'Case Risk Escalation Email', c.id, true
from notification_channel c
where c.channel_code = 'EMAIL'
  and not exists (
      select 1
      from notification_template
      where template_code = 'CASE_RISK_ESCALATION_EMAIL'
  );

insert into notification_template_version (
    template_id,
    version_no,
    subject_template,
    body_template,
    content_type,
    language_code,
    active,
    approved
)
select t.id,
       1,
       $$Action required: [[${caseId}]] is [[${riskRating}]] risk and due by [[${slaDueAt}]]$$,
       $$<!doctype html>
<html>
<body style="margin:0;padding:0;background:#f6f7f9;font-family:Arial,Helvetica,sans-serif;color:#1f2937;">
  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background:#f6f7f9;padding:24px 0;">
    <tr>
      <td align="center">
        <table role="presentation" width="680" cellspacing="0" cellpadding="0" style="width:680px;max-width:100%;background:#ffffff;border:1px solid #e5e7eb;">
          <tr>
            <td style="padding:24px 28px;border-bottom:1px solid #e5e7eb;">
              <div style="font-size:12px;text-transform:uppercase;color:#6b7280;letter-spacing:.04em;">Risk escalation</div>
              <h1 style="margin:8px 0 0;font-size:22px;line-height:1.3;color:#111827;">
                Case [[${caseId}]] requires review
              </h1>
            </td>
          </tr>

          <tr>
            <td style="padding:24px 28px;">
              <p style="margin:0 0 16px;font-size:15px;line-height:1.6;">
                Hello [[${assignedToName} ?: 'Team']],
              </p>
              <p style="margin:0 0 16px;font-size:15px;line-height:1.6;">
                A [[${caseType}]] case has moved to <strong>[[${status}]]</strong> with
                <strong>[[${riskRating}]]</strong> risk rating.
              </p>

              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="margin:18px 0;border-collapse:collapse;">
                <tr>
                  <td style="padding:10px 12px;background:#f9fafb;border:1px solid #e5e7eb;font-size:13px;color:#6b7280;">Case ID</td>
                  <td style="padding:10px 12px;border:1px solid #e5e7eb;font-size:13px;">[[${caseId}]]</td>
                </tr>
                <tr>
                  <td style="padding:10px 12px;background:#f9fafb;border:1px solid #e5e7eb;font-size:13px;color:#6b7280;">SLA due</td>
                  <td style="padding:10px 12px;border:1px solid #e5e7eb;font-size:13px;">[[${slaDueAt}]]</td>
                </tr>
                <tr>
                  <td style="padding:10px 12px;background:#f9fafb;border:1px solid #e5e7eb;font-size:13px;color:#6b7280;">Owner email</td>
                  <td style="padding:10px 12px;border:1px solid #e5e7eb;font-size:13px;">[[${assignedToEmail}]]</td>
                </tr>
              </table>

              <div th:if="${overdue}" style="margin:18px 0;padding:14px 16px;background:#fef2f2;border:1px solid #fecaca;color:#991b1b;font-size:14px;line-height:1.5;">
                This case is currently overdue. Please complete the required actions immediately.
              </div>

              <div th:unless="${overdue}" style="margin:18px 0;padding:14px 16px;background:#eff6ff;border:1px solid #bfdbfe;color:#1e40af;font-size:14px;line-height:1.5;">
                This case is still within SLA. Please complete the required actions before the due time.
              </div>

              <h2 style="margin:24px 0 10px;font-size:16px;color:#111827;">Risk items</h2>
              <table th:if="${riskItems != null and !#lists.isEmpty(riskItems)}" role="presentation" width="100%" cellspacing="0" cellpadding="0" style="border-collapse:collapse;">
                <thead>
                  <tr>
                    <th align="left" style="padding:10px 12px;background:#f3f4f6;border:1px solid #e5e7eb;font-size:12px;color:#374151;">Item</th>
                    <th align="left" style="padding:10px 12px;background:#f3f4f6;border:1px solid #e5e7eb;font-size:12px;color:#374151;">Severity</th>
                    <th align="left" style="padding:10px 12px;background:#f3f4f6;border:1px solid #e5e7eb;font-size:12px;color:#374151;">Detail</th>
                  </tr>
                </thead>
                <tbody>
                  <tr th:each="risk : ${riskItems}">
                    <td style="padding:10px 12px;border:1px solid #e5e7eb;font-size:13px;" th:text="${risk.name}">Risk name</td>
                    <td style="padding:10px 12px;border:1px solid #e5e7eb;font-size:13px;" th:text="${risk.severity}">Severity</td>
                    <td style="padding:10px 12px;border:1px solid #e5e7eb;font-size:13px;" th:text="${risk.detail}">Detail</td>
                  </tr>
                </tbody>
              </table>
              <p th:if="${riskItems == null or #lists.isEmpty(riskItems)}" style="margin:8px 0 0;font-size:14px;color:#6b7280;">
                No detailed risk items were supplied with this event.
              </p>

              <h2 style="margin:24px 0 10px;font-size:16px;color:#111827;">Required actions</h2>
              <ol th:if="${requiredActions != null and !#lists.isEmpty(requiredActions)}" style="margin:0 0 20px;padding-left:22px;font-size:14px;line-height:1.7;">
                <li th:each="action : ${requiredActions}" th:text="${action}">Required action</li>
              </ol>
              <p th:if="${requiredActions == null or #lists.isEmpty(requiredActions)}" style="margin:0 0 20px;font-size:14px;color:#6b7280;">
                No explicit action list was supplied. Review the case and add an operational note.
              </p>

              <p style="margin:22px 0 0;">
                <a th:href="${portalUrl}" style="display:inline-block;background:#111827;color:#ffffff;text-decoration:none;padding:12px 18px;font-size:14px;">
                  Open case workspace
                </a>
              </p>

              <p style="margin:22px 0 0;font-size:12px;color:#6b7280;line-height:1.5;">
                Correlation ID: [[${correlationId} ?: 'not provided']]
              </p>
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>$$,
       'HTML',
       'en',
       true,
       true
from notification_template t
where t.template_code = 'CASE_RISK_ESCALATION_EMAIL'
  and not exists (
      select 1
      from notification_template_version tv
      where tv.template_id = t.id
        and tv.version_no = 1
  );

insert into notification_rule (
    event_type_id,
    rule_code,
    rule_name,
    priority,
    active
)
select e.id,
       'CASE_RISK_ESCALATION_EMAIL_RULE',
       'Send email for high risk case escalation',
       5,
       true
from notification_event_type e
where e.event_code = 'CASE_RISK_ESCALATED'
  and not exists (
      select 1
      from notification_rule
      where rule_code = 'CASE_RISK_ESCALATION_EMAIL_RULE'
  );

insert into notification_rule_condition (rule_id, field_name, operator, field_value, value_type)
select r.id, 'caseType', 'EQUALS', 'COVENANT', 'STRING'
from notification_rule r
where r.rule_code = 'CASE_RISK_ESCALATION_EMAIL_RULE'
  and not exists (
      select 1
      from notification_rule_condition c
      where c.rule_id = r.id
        and c.field_name = 'caseType'
  );

insert into notification_rule_condition (rule_id, field_name, operator, field_value, value_type)
select r.id, 'riskRating', 'IN', 'HIGH,CRITICAL', 'STRING'
from notification_rule r
where r.rule_code = 'CASE_RISK_ESCALATION_EMAIL_RULE'
  and not exists (
      select 1
      from notification_rule_condition c
      where c.rule_id = r.id
        and c.field_name = 'riskRating'
  );

insert into notification_action (
    rule_id,
    channel_id,
    template_version_id,
    provider_id,
    action_code,
    priority,
    mandatory,
    active
)
select r.id,
       c.id,
       tv.id,
       p.id,
       'SEND_CASE_RISK_ESCALATION_EMAIL',
       5,
       true,
       true
from notification_rule r
join notification_channel c on c.channel_code = 'EMAIL'
join notification_template t on t.template_code = 'CASE_RISK_ESCALATION_EMAIL'
join notification_template_version tv on tv.template_id = t.id and tv.version_no = 1
left join delivery_provider p on p.channel_id = c.id and p.provider_code = 'SMTP_MAILPIT'
where r.rule_code = 'CASE_RISK_ESCALATION_EMAIL_RULE'
  and not exists (
      select 1
      from notification_action a
      where a.rule_id = r.id
        and a.action_code = 'SEND_CASE_RISK_ESCALATION_EMAIL'
  );

insert into notification_recipient (action_id, recipient_type, recipient_role, recipient_value, active)
select a.id, 'EVENT_FIELD', 'TO', 'assignedToEmail', true
from notification_action a
where a.action_code = 'SEND_CASE_RISK_ESCALATION_EMAIL'
  and not exists (
      select 1
      from notification_recipient rr
      where rr.action_id = a.id
        and rr.recipient_role = 'TO'
        and rr.recipient_value = 'assignedToEmail'
  );

insert into notification_recipient (action_id, recipient_type, recipient_role, recipient_value, active)
select a.id, 'EVENT_FIELD', 'CC', 'riskOwnerEmail', true
from notification_action a
where a.action_code = 'SEND_CASE_RISK_ESCALATION_EMAIL'
  and not exists (
      select 1
      from notification_recipient rr
      where rr.action_id = a.id
        and rr.recipient_role = 'CC'
        and rr.recipient_value = 'riskOwnerEmail'
  );

insert into notification_recipient (action_id, recipient_type, recipient_role, recipient_value, active)
select a.id, 'DL', 'CC', 'risk-operations@example.com', true
from notification_action a
where a.action_code = 'SEND_CASE_RISK_ESCALATION_EMAIL'
  and not exists (
      select 1
      from notification_recipient rr
      where rr.action_id = a.id
        and rr.recipient_role = 'CC'
        and rr.recipient_value = 'risk-operations@example.com'
  );

insert into notification_recipient (action_id, recipient_type, recipient_role, recipient_value, active)
select a.id, 'STATIC_EMAIL', 'BCC', 'compliance-audit@example.com', true
from notification_action a
where a.action_code = 'SEND_CASE_RISK_ESCALATION_EMAIL'
  and not exists (
      select 1
      from notification_recipient rr
      where rr.action_id = a.id
        and rr.recipient_role = 'BCC'
        and rr.recipient_value = 'compliance-audit@example.com'
  );

commit;
