-- On a client's message: the suggested answer that nobody has sent yet.
-- On an answer from staff: the suggestion it was made from, so that both can be compared.
ALTER TABLE message ADD COLUMN ai_draft text;
