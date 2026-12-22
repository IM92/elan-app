package rs.elan.app.analytics;

/**
 * Where a visitor of the home page came from. The browser works it out and sends only the answer. SEARCH includes
 * AI assistants, SOCIAL is every network but Instagram, REFERRAL any other website or tagged link, and DIRECT
 * everybody whose browser does not say.
 */
enum VisitSource { INSTAGRAM, SEARCH, SOCIAL, REFERRAL, DIRECT, ADS }
