-- What the client did last without the reception. Only matters while "unseen" is true.
ALTER TABLE appointment ADD COLUMN client_action varchar(20)
    CHECK (client_action IN ('BOOKED', 'MOVED', 'CANCELLED'));
UPDATE appointment SET client_action = 'BOOKED' WHERE unseen;

-- True from the moment the clinic cancels or moves an appointment until somebody has told the client.
ALTER TABLE appointment ADD COLUMN inform_client boolean NOT NULL DEFAULT false;
CREATE INDEX appointment_inform_client_idx ON appointment (starts_at) WHERE inform_client;
