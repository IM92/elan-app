-- How many visits to the home page took each step, per day. Only totals: nothing here says who the visitors were.
CREATE TABLE website_visit_count (
    -- The clinic's day, not the UTC one.
    day    date        NOT NULL,
    source varchar(20) NOT NULL CHECK (source IN
        ('INSTAGRAM', 'SEARCH', 'SOCIAL', 'REFERRAL', 'DIRECT', 'ADS')),
    step   varchar(20) NOT NULL CHECK (step IN ('VISIT', 'CHAT', 'WAITLIST', 'BOOKING')),
    visits integer     NOT NULL CHECK (visits > 0),
    PRIMARY KEY (day, source, step)
);
