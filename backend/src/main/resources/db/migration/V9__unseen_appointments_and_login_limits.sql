-- True until the reception has noticed an appointment that a client booked without them.
ALTER TABLE appointment ADD COLUMN unseen boolean NOT NULL DEFAULT false;
CREATE INDEX appointment_unseen_idx ON appointment (starts_at) WHERE unseen;

-- Wrong passwords are now counted per address in memory. Locking the account let anybody keep staff out.
ALTER TABLE staff DROP COLUMN failed_logins, DROP COLUMN locked_until;
