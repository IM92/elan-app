ALTER TABLE conversation DROP CONSTRAINT conversation_channel_check;
ALTER TABLE conversation ADD CONSTRAINT conversation_channel_check CHECK (channel IN ('WEB', 'INSTAGRAM', 'WHATSAPP', 'SMS'));
-- Only visitors of the website chat hold a secret.
ALTER TABLE conversation ALTER COLUMN token_hash DROP NOT NULL;
-- The phone number, or on Instagram the id of the account; and the name to show for the person.
ALTER TABLE conversation ADD COLUMN contact_id varchar(200);
ALTER TABLE conversation ADD COLUMN contact_name varchar(200);
ALTER TABLE conversation ADD CONSTRAINT conversation_contact_key UNIQUE (channel, contact_id);
ALTER TABLE conversation ADD CONSTRAINT conversation_identity_check CHECK (
    (channel = 'WEB' AND token_hash IS NOT NULL AND contact_id IS NULL)
    OR (channel <> 'WEB' AND token_hash IS NULL AND contact_id IS NOT NULL));

-- The other app's id of the message. Apps repeat a delivery when they are unsure that it arrived.
ALTER TABLE message ADD COLUMN external_id varchar(200);
ALTER TABLE message ADD CONSTRAINT message_external_key UNIQUE (conversation_id, external_id);
-- The person also sent a photo. The photo itself is never stored.
ALTER TABLE message ADD COLUMN photo boolean NOT NULL DEFAULT false;

-- VIBER stays, because appointments with it may exist.
ALTER TABLE appointment DROP CONSTRAINT appointment_source_check;
ALTER TABLE appointment ADD CONSTRAINT appointment_source_check
    CHECK (source IN ('WEB', 'INSTAGRAM', 'WHATSAPP', 'SMS', 'VIBER', 'PHONE', 'RECEPTION'));
