INSERT INTO templates (id, version, channel, body, required_keys) VALUES
  ('welcome', 1, 'EMAIL', 'Hello {{name}}', 'name'),
  ('welcome', 1, 'SMS', 'Hello {{name}}', 'name'),
  ('welcome', 1, 'PUSH', 'Hello {{name}}', 'name'),
  ('reminder', 1, 'EMAIL', 'Reminder: {{slot}}', 'slot'),
  ('reminder', 1, 'SMS', 'Reminder: {{slot}}', 'slot'),
  ('reminder', 1, 'PUSH', 'Reminder: {{slot}}', 'slot');

INSERT INTO preferences (recipient, channel, opted_in) VALUES
  ('user-a@example.test', 'EMAIL', true),
  ('user-b@example.test', 'EMAIL', true),
  ('transient@example.test', 'EMAIL', true),
  ('permanent@example.test', 'EMAIL', true),
  ('timeout@example.test', 'EMAIL', true),
  ('optout@example.test', 'EMAIL', false),
  ('+15551001', 'SMS', true),
  ('+15551002', 'SMS', true),
  ('+15551999', 'SMS', true),
  ('device-a', 'PUSH', true),
  ('device-timeout', 'PUSH', true);
