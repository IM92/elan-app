-- Ukrainian (uk) as a fourth language for clients.
ALTER TABLE client DROP CONSTRAINT client_preferred_language_check;
ALTER TABLE client ADD CONSTRAINT client_preferred_language_check
    CHECK (preferred_language IN ('sr', 'en', 'ru', 'uk'));

ALTER TABLE waitlist_entry DROP CONSTRAINT waitlist_entry_preferred_language_check;
ALTER TABLE waitlist_entry ADD CONSTRAINT waitlist_entry_preferred_language_check
    CHECK (preferred_language IN ('sr', 'en', 'ru', 'uk'));

ALTER TABLE conversation DROP CONSTRAINT conversation_language_check;
ALTER TABLE conversation ADD CONSTRAINT conversation_language_check
    CHECK (language IN ('sr', 'en', 'ru', 'uk'));

-- What visitors of the website read in other languages. Without a translation they see the Serbian name.
ALTER TABLE treatment
    ADD COLUMN name_en varchar(100),
    ADD COLUMN name_ru varchar(100),
    ADD COLUMN name_uk varchar(100);
