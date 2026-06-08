-- Sample enterprise configuration for the notification tables.
-- Run this after Hibernate has created the schema, or translate it into Flyway/Liquibase migrations.

insert into notification_event_type (event_code, description, active)
values ('CASE_STATUS_CHANGED', 'Case status assignment or status change event', true);

insert into notification_channel (channel_code, active)
values ('EMAIL', true),
       ('SMS', true);

insert into delivery_provider (channel_id, provider_code, provider_name, priority, active)
select id, 'LOG_EMAIL', 'Logging Email Provider', 100, true
from notification_channel
where channel_code = 'EMAIL';

insert into delivery_provider (channel_id, provider_code, provider_name, priority, active)
select id, 'LOG_SMS', 'Logging SMS Provider', 100, true
from notification_channel
where channel_code = 'SMS';

insert into notification_template (template_code, template_name, channel_id, active)
select 'COVENANT_OPEN_EMAIL', 'Covenant Open Email', id, true
from notification_channel
where channel_code = 'EMAIL';

insert into notification_template (template_code, template_name, channel_id, active)
select 'COVENANT_OPEN_SMS', 'Covenant Open SMS', id, true
from notification_channel
where channel_code = 'SMS';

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
select id,
       1,
       'Covenant case [[${caseId}]] is [[${status}]]',
       '<p>Hello [[${assignedToName}]],</p><p>Covenant case [[${caseId}]] has been assigned to you with status [[${status}]].</p>',
       'HTML',
       'en',
       true,
       true
from notification_template
where template_code = 'COVENANT_OPEN_EMAIL';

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
select id,
       1,
       null,
       'Covenant case [[${caseId}]] assigned to you with status [[${status}]].',
       'TEXT',
       'en',
       true,
       true
from notification_template
where template_code = 'COVENANT_OPEN_SMS';

insert into notification_rule (
    event_type_id,
    rule_code,
    rule_name,
    priority,
    active
)
select id,
       'COVENANT_OPEN_NOTIFICATION',
       'Send notifications for COVENANT OPEN cases',
       10,
       true
from notification_event_type
where event_code = 'CASE_STATUS_CHANGED';

insert into notification_rule_condition (rule_id, field_name, operator, field_value, value_type)
select id, 'caseType', 'EQUALS', 'COVENANT', 'STRING'
from notification_rule
where rule_code = 'COVENANT_OPEN_NOTIFICATION';

insert into notification_rule_condition (rule_id, field_name, operator, field_value, value_type)
select id, 'status', 'EQUALS', 'OPEN', 'STRING'
from notification_rule
where rule_code = 'COVENANT_OPEN_NOTIFICATION';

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
       'SEND_COVENANT_OPEN_EMAIL',
       10,
       true,
       true
from notification_rule r
join notification_channel c on c.channel_code = 'EMAIL'
join notification_template t on t.template_code = 'COVENANT_OPEN_EMAIL'
join notification_template_version tv on tv.template_id = t.id and tv.version_no = 1
left join delivery_provider p on p.channel_id = c.id and p.provider_code = 'LOG_EMAIL'
where r.rule_code = 'COVENANT_OPEN_NOTIFICATION';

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
       'SEND_COVENANT_OPEN_SMS',
       20,
       false,
       true
from notification_rule r
join notification_channel c on c.channel_code = 'SMS'
join notification_template t on t.template_code = 'COVENANT_OPEN_SMS'
join notification_template_version tv on tv.template_id = t.id and tv.version_no = 1
left join delivery_provider p on p.channel_id = c.id and p.provider_code = 'LOG_SMS'
where r.rule_code = 'COVENANT_OPEN_NOTIFICATION';

insert into notification_recipient (action_id, recipient_type, recipient_role, recipient_value, active)
select id, 'EVENT_FIELD', 'TO', 'assignedToEmail', true
from notification_action
where action_code = 'SEND_COVENANT_OPEN_EMAIL';

insert into notification_recipient (action_id, recipient_type, recipient_role, recipient_value, active)
select id, 'DL', 'CC', 'covenant-dl@example.com', true
from notification_action
where action_code = 'SEND_COVENANT_OPEN_EMAIL';

insert into notification_recipient (action_id, recipient_type, recipient_role, recipient_value, active)
select id, 'STATIC_EMAIL', 'BCC', 'compliance-audit@example.com', true
from notification_action
where action_code = 'SEND_COVENANT_OPEN_EMAIL';

insert into notification_recipient (action_id, recipient_type, recipient_role, recipient_value, active)
select id, 'EVENT_FIELD', 'TO', 'assignedToPhone', true
from notification_action
where action_code = 'SEND_COVENANT_OPEN_SMS';
