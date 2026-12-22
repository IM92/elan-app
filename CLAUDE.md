# ÉLAN Institute – clinic operations app

Internal app for an aesthetic medicine clinic (Belgrade Waterfront, Serbia):
one inbox for Instagram / WhatsApp / SMS / web messages, appointment scheduling with
rooms and devices, waitlist, staff tasks, stock alerts and an owner overview.
This is NOT a medical record system: no diagnoses, no clinical notes, no
treatment photos. The clinic keeps those in its certified medical software.

## Stack

- Backend: Java 21, Spring Boot 4.2, Spring Web, Spring Data JPA, Spring Security,
  Bean Validation, Flyway, PostgreSQL 16
- Tests: JUnit 5, AssertJ, Testcontainers (real PostgreSQL, never H2)
- Frontend: React 19, TypeScript, Vite, Tailwind, TanStack Query, React Router
- API docs: springdoc-openapi; the frontend's API types are generated from it
- Local dev: docker compose (postgres) + `./mvnw spring-boot:run` + `npm run dev`

## Repository layout

```
backend/    Spring Boot app (package rs.elan.app)
frontend/   React app
deploy/     What runs on the servers: compose file, scripts, README
docker-compose.yml
CLAUDE.md
```

Backend packages are by feature, not by layer:
`scheduling`, `clients`, `messaging`, `reminders`, `waitlist`, `tasks`, `stock`, `staff`,
`analytics`, `audit`, `integrations`, `common`. Inside a feature: `*Controller`,
`*Service`, `*Repository`, entities, and DTOs as Java records.

## Commands

- `cp .env.example .env` – once, then fill in the passwords
- `docker compose up -d` – start PostgreSQL
- `cd backend && ./mvnw verify` – build and run all tests (must pass before you finish a task)
- `cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` – run; the database starts empty, with one
  administrator from `ELAN_FIRST_ADMIN_USERNAME` and `ELAN_FIRST_ADMIN_PASSWORD`. Profiles `dev,demo` also add demo data
- `cd frontend && npm run dev` / `npm run build` / `npm run lint` / `npm test`
- `cd frontend && npm run generate:api` – regenerate `src/api/schema.ts` after an API change (run `./mvnw verify` first)

## Deployment

GitHub Actions tests every push (`.github/workflows/ci.yml`). `main` then goes to the test server by itself, production
only by hand and only with a version that has run on test. Steps and settings are in `deploy/README.md`.

- Test and production share nothing. Real data never goes to test, which runs the `dev,testserver` profiles behind a password.
- The logs of the workflows are public while the repository is: never print app logs, addresses or settings there.
- When a new version does not start, the previous one runs again on the already migrated database. A migration must
  therefore work with the previous version too: add first, remove in a later version.
- The Content-Security-Policy in `frontend/Caddyfile` allows only our own files. A new outside source has to be added there.

## Domain model

- **Staff**: name, roles (a set: ADMIN, RECEPTION, DOCTOR, NURSE; one person can hold several), active
- **Client**: first/last name, phone, instagram handle, email, preferred_language (sr, en, ru, uk = Ukrainian; default sr),
  reminder consent and marketing consent (each a timestamp, null = not given)
- **Treatment**: name (Serbian), name_en, name_ru, name_uk (nullable, for the website), duration_min, buffer_min (cleaning/sterilisation after; blocks room and device),
  staff_buffer_min (default 5; blocks the staff member), performed_by roles (any one of them),
  required room type, required device type (nullable), consultation (yes/no), requires_prior_consultation
- **Room**: name, room type
- **Device**: name, device type, home room (the only room it is used in; null = can be moved)
- **WorkingHours** (weekly shifts per staff member, clinic time), **Absence** (staff member, from, to),
  **Closure** (whole days on which the clinic is closed)
- **SameDayApproval**: client, treatment, day, approved_by, approved_at
- **Appointment**: client, treatment, staff, room, device (nullable), starts_at, ends_at,
  blocked_until (= ends_at + buffer_min, for room and device), staff_blocked_until
  (= ends_at + staff_buffer_min), both set on create/update, status, source
  (WEB, INSTAGRAM, WHATSAPP, SMS, PHONE, RECEPTION; VIBER only on old rows), created_by (null = booked by the
  client on the website, in the chat or the calendar), unseen (booked, moved or cancelled by the client and not yet
  noticed by the reception, which marks it as seen in the calendar) with client_action (which of the three),
  inform_client (moved or cancelled by the clinic, and nobody has told the client yet),
  version (optimistic lock)
- **Appointment status**: HELD (temporary hold, has expires_at) → CONFIRMED → CHECKED_IN →
  COMPLETED; or CANCELLED, NO_SHOW, EXPIRED
- **WaitlistEntry**: name, contact, preferred_language, interest (own words), treatment (nullable, set by staff),
  contact consent (covers only the waitlist), status (NEW, CONTACTED, BOOKED, CLOSED), note, client (nullable, set
  when the person is booked)
- **Conversation**: channel (WEB, INSTAGRAM, WHATSAPP, SMS), language, client (nullable), handler (BOT, RECEPTION, DOCTOR; BOT only
  for WEB), waiting_since; outside the website also contact_id (phone number or Instagram id, unique per channel)
  and contact_name
- **Message**: conversation, direction, body, category (GENERAL, BOOKING, MEDICAL, COMPLAINT, SPAM),
  photo (yes/no), external_id (the other app's id, so a repeated delivery is stored once),
  ai_draft (on a client's message: a suggestion not sent yet; on an answer: the suggestion it was made from),
  approved_by, sent_at
- **Task**: title, note, for one staff member, one role or everyone, due date, created_by (null = the app
  itself), done_by, done_at.
  People see tasks for them, for their roles, for everyone and their own; ADMIN sees all
- **StockItem** (name, unit, minimum) with **StockBatch** (one delivery: quantity, expiry date). Low = usable quantity
  at or below the minimum; expired batches do not count; use takes what expires first
- **Reminder**: appointment, kind (DAY_BEFORE, FIRST_VISIT), starts_at (the time it reminds of), status (SENDING, SENT,
  RETRY, FAILED), channel, attempts. Unique per appointment, kind and time: never twice, but again after a move
- **AuditLog**
- **website_visit_count**: visits to the home page per day, source (INSTAGRAM, SEARCH, SOCIAL, REFERRAL,
  DIRECT, ADS) and step (VISIT, CHAT, WAITLIST, BOOKING). Totals only, nothing about single visitors

## Business rules (do not weaken these)

1. **No overlaps, enforced in the database.** PostgreSQL EXCLUDE constraints (btree_gist)
   on `tstzrange(starts_at, blocked_until)` per room and per device, and on
   `tstzrange(starts_at, staff_blocked_until)` per staff member,
   for statuses HELD, CONFIRMED, CHECKED_IN, COMPLETED. The cleaning buffer never blocks the staff
   member. Completing a visit restarts both buffers from the real end, so a room is never free before
   it is clean; after a late finish they stop at the next appointment.
   Java checks first for a friendly message, but the constraint is the source of truth.
   Map the constraint violation to HTTP 409 with a clear Serbian message.
2. **Holds.** Offering a slot creates a HELD appointment for 10 minutes. A scheduled job
   marks expired holds EXPIRED. Whoever confirms first gets the slot.
   Every booking also releases lapsed holds first, so they never block a slot until the job runs.
   Clients can book or move by themselves only until 2 hours before (`elan.booking-minimum-notice`).
3. **Availability** = staff working hours minus appointments, for a staff member with the
   right role, a free room of the right type and a free device of the right type, at the
   same time, including the buffers (buffer_min for room and device, staff_buffer_min for staff).
4. **New clients start with a consultation** when the treatment requires it: the client needs a
   COMPLETED appointment for a treatment marked as consultation.
5. **Two treatments on the same day for one client** need doctor approval, stored per client,
   treatment and day. A consultation counts as a treatment here.
6. **AI never sends anything by itself.** It writes `ai_draft`; a staff member approves
   and sends. Approval is stored (who, when).
   One exception, for tests with invented clients only: the website chatbot answers and books by itself
   when `elan.chatbot.enabled` is true (dev profile). It stays off for real clients until the clinic
   decides otherwise. It has no way around the other rules: it books through the same service as the
   reception, reaches only appointments of its own visitor, and never answers medical messages.
7. **Medical messages go to a doctor.** Anything about symptoms, reactions, pain,
   swelling, pregnancy, allergies, medication or suitability is category MEDICAL: no AI
   draft, the doctor and reception are notified immediately. When unsure, classify as MEDICAL.
   In the chat, a fixed (not AI) text says that a doctor will answer, and the chatbot stays silent until
   a doctor returns the conversation to it.
8. **Reminders**: 24 h before every appointment, plus 2 h before a client's first visit.
   Only to clients with a channel and consent, in the client's preferred_language.
   The website form and the chat ask "Želite li podsetnik?"; only the client's own clear yes counts as consent.
   Whoever books later than 24 h ahead is reminded at once, but not in the last 3 h.
   A confirmed appointment that cannot take place (absence, closure, changed hours, person no longer active) stays
   booked and is listed for the reception, worked out live and not stored. For it and for what the clinic cancels
   or moves, `ClientNoticeService` prepares a text with up to three free slots (`notice.*` in client-texts, never
   naming the treatment); staff call or send it themselves.
9. **Every change to an appointment, message approval or client record writes an
   AuditLog row** (who, what, when, old → new).

## Security and privacy

- Health-related data: least privilege by role; RECEPTION does not see message content
  marked MEDICAL beyond the preview, DOCTOR does.
- Wrong passwords block the address they come from for 15 minutes, never the account: otherwise anybody could keep
  staff out. All limits per address need `ELAN_FORWARD_HEADERS=native` when the app runs behind a proxy.
- Only whoever has the phone learns from the website whether its number is known: the answer comes after the SMS code.
- Never log message bodies, phone numbers or names. Log ids. Never put them in a URL either.
- Secrets only from environment variables, never in code or `application.yml`.
- Times stored as `timestamptz` in UTC, shown in Europe/Belgrade.
- Hosting must be in the EU.

## Integrations

Instagram, WhatsApp, SMS and the AI model each sit behind an interface in `integrations`
(`InstagramClient`, `WhatsAppClient`, `SmsClient`, `ReplyDraftService`, `ChatAssistant`) with a fake
implementation for dev and tests. Never call real external APIs from tests.

- **Reminders** (`ReminderService`) go through a `ReminderChannel` interface: WhatsApp first, then SMS, then email (Viber
  is left out). The next channel is tried only when the previous one certainly refused the message; when that is
  unclear, nothing more is sent. After three failed attempts, or an unclear one, the reception gets a task to call.
  The texts never name the treatment. `elan.reminders.enabled` stays off (dev profile: on, going nowhere) until a
  channel is connected and the clinic has approved the texts. To settle when WhatsApp is connected: reminders need
  message templates approved by Meta, and WhatsApp reports only later that a number has no WhatsApp, so the step to
  SMS must then also follow that report.
- **Instagram, WhatsApp and SMS** are not connected yet. With `elan.channels.simulated` (dev profile) staff type in test
  messages in the inbox and answers go nowhere; without it sending fails instead of pretending. A real webhook only
  has to verify the sender and call `ChannelService.receive`. Nobody but staff answers there. Staff can answer
  freely for 7 days on Instagram and 24 hours on WhatsApp after the client's last message; the apps refuse later ones.
  Messages are sorted by word lists (`MessageSorter`), not by AI, and everything that is not clearly harmless counts as
  MEDICAL. Staff can correct a category (audited), but only a doctor can take MEDICAL away. Receiving SMS in Serbia
  still needs a provider that supports it.
- **Suggested replies** (`ReplyDraftService`, `DraftService`): only when staff ask for one, for the client's last
  unanswered message. Nothing medical or unsorted goes to the AI, and `ChatAssistant.assess` checks once more: if it
  says MEDICAL, the message goes to the doctor. The AI can only look up free slots and marks unknown facts in
  [brackets], which must be filled in before sending. `elan.drafts.enabled` stays off (dev profile: on) until the
  clinic agrees that real messages may go to the AI provider.
- **Photos** clients send are never stored. The inbox shows "Fotografija primljena" with a link
  to the original app.
- **Website chatbot** (`ChatAssistant`, Claude API): public endpoints under `/api/public/chat`, limited per
  address and per day. The key comes from `ANTHROPIC_API_KEY`. Try it at `/chat` in the frontend. Before real
  clients use it, check where the AI provider processes and keeps the data (hosting must be in the EU).
- **Home page** for visitors at `/` in the frontend (staff sign in at `/login`), fed by `/api/public/website`:
  active treatments, free slots and booking. `ELAN_BOOKING_OPEN` (default false) decides what it offers: the
  waitlist until the clinic opens, links to the booking page after that.
- **Booking page** at `/booking`: a month with the number of free times per day, the times of the chosen day beside it,
  then the visitor's details and the SMS code. The calendar stays in place through all steps. Before the opening it
  leads back to the waitlist, except in the dev profile (`elan.booking-preview`), where the home page links to it as a
  demo that books in the trial database. Booking is for new clients only and goes
  through the same service as the reception; a known phone number is sent to the reception. The setting does not
  change what the chatbot can book. Both pages share `SiteFrame`, links between them come from `useHome()`. Texts in
  square brackets (prices, address, hours) wait for the clinic, and so does its approval of the pictures and the
  doctor's biography.
- **Phone verification** (`PhoneVerification`): the booking calendar sends a code by SMS and books only with it. A code is
  valid for 10 minutes and 5 wrong guesses; at most 3 per number and hour and 100 a day in all, because each one
  costs money. With `elan.channels.simulated` no SMS is sent and the page shows the code itself. Until an
  SMS service is connected nobody else can book on the website, so connect one before setting `ELAN_BOOKING_OPEN`.
- **Analytics** (`/analytics` in the frontend, ADMIN only): website visits, visitors on the site now, bookings per
  channel and use of the AI. The home page reports visits in the background without cookies or browser storage and
  sends only the source and the step, never an address or an id that is stored; keep it that way. The step
  BOOKING covers the booking page and the chat on the home page. Instagram visits are
  recognised by `?utm_source=instagram` (the link for the clinic's profile), the Instagram app or the referrer, ads by `utm_medium`. Bookings
  and AI use are counted from the audit log and messages. Meta's API no longer gives visits to the Instagram profile
  (`profile_views` ended in January 2025); reach and views could be connected with the clinic's professional account.
- **Website waitlist form**: the clinic website posts to one public endpoint of our API. It is
  rate-limited, strictly validated and ready for a CAPTCHA token (`CaptchaVerifier`, accepts everybody for now).
  `POST /api/public/waitlist` with firstName, lastName, phone, email, language, interest, contactConsent and
  captchaToken; the website's address must be in `ELAN_WEBSITE_ORIGINS`.

## Conventions

- Code, identifiers, commits and API in English. Staff UI text in Serbian
  (Latin script) only for now, in translation files.
- Client-facing texts (reminders, confirmations, waitlist replies) live in per-language templates
  (sr, en, ru, uk), chosen by the client's preferred_language. Russian and Ukrainian are pending confirmation
  from the clinic.
- The public pages exist in the same four languages, one file each (`home.*.json`, `chat.json`; a test finds missing
  texts). The address says the language: `/` is Serbian, `/en`, `/ru` and `/uk` the others. Components take texts,
  language and server access from `useHome()`. Under `/api/public` problems are explained in the language of
  `Accept-Language` (`messages_*.properties`); staff always get Serbian.
- A new language needs its own medical words in `MedicalWords` and `MessageSorter` before clients may use it.
- Flyway: never edit a migration that has been applied; add a new one.
- DTOs are records; never expose JPA entities from controllers.
- Errors as RFC 7807 problem details.
- Each new endpoint gets an integration test with Testcontainers.
- Starting the app never adds data, except with the profile `demo`, which is off by default. Demo data is clearly fictional: invented names, phone numbers
  starting with +381 60 555.

## Frontend look

Matches the ÉLAN brand, kept calm for all-day use:
- Burgundy #4A0E18 (sidebar), #6B1322 (primary buttons, links), blush #F2DFDC,
  background #FBF8F8, text #2A1417, muted #6A4347
- Cormorant Garamond only for the logo and screen titles; Figtree for everything else.
  Neither Figtree nor Gloock has Cyrillic letters, so Onest and Playfair Display stand in for those
- Status colours differ in colour AND label: confirmed (neutral), waiting (amber),
  urgent for doctor (red with icon) – urgent is never burgundy
- The home page follows the clinic's Instagram instead: only burgundy #5A0016, white and black, Gloock for titles, arches,
  rounded buttons and an awning edge. It moves a little when it opens and while scrolling, never with reduced motion
- Touch targets ≥ 44 px (reception uses a tablet), WCAG AA contrast

## Definition of done

`./mvnw verify` and `npm run build` pass, new behaviour has tests, migrations are
added (not edited), and no business rule above is weakened.
