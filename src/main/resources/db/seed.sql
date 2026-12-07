-- Sample data for the ticketing service (PostgreSQL).
--
-- Safe to run any number of times. Event start times are relative to now() and are refreshed on
-- every run: upcoming events stay upcoming, and evt_gate_demo starts two hours after the seed
-- runs, which is inside the ticket validation entry window. Load it with SEED_DATABASE=always:
-- the service then runs it on startup and again every hour (SeedDataRefresher), so the data
-- never goes stale on a long-running cloud instance. It can also be run with psql.
--
-- Relative times, gates, evt_gate_demo, and its restock: AI Generated (Claude Code,
-- Claude Opus 5.5), reviewed by Aditya Unnikrishnan.

-- Seed venues
INSERT INTO venues (venue_id, name, city) VALUES
  ('venue_001', 'Madison Square Garden', 'New York'),
  ('venue_002', 'Barclays Center', 'Brooklyn'),
  ('venue_003', 'United Center', 'Chicago')
    ON CONFLICT (venue_id) DO NOTHING;

-- Seed entrance gates used by ticket validation (Operation 4)
INSERT INTO venue_gates (gate_id, venue_id, name) VALUES
  ('gate-msg-north', 'venue_001', 'MSG North (7th Ave)'),
  ('gate-msg-south', 'venue_001', 'MSG South (8th Ave)'),
  ('gate-barclays-main', 'venue_002', 'Barclays Main Plaza'),
  ('gate-uc-east', 'venue_003', 'United Center East'),
  ('gate-uc-west', 'venue_003', 'United Center West')
    ON CONFLICT (gate_id) DO NOTHING;

-- Seed events
INSERT INTO events (
    event_id,
    name,
    category,
    start_time,
    min_price,
    max_price,
    currency,
    venue_id
) VALUES
      ('evt_gate_demo', 'Doors Open Demo Night', 'concert',
       now() + interval '2 hours', 40.00, 90.00, 'USD', 'venue_001'),

      ('evt_001', 'Coldplay Live', 'concert',
       date_trunc('hour', now()) + interval '14 days 19 hours', 85.00, 240.00, 'USD', 'venue_001'),

      ('evt_002', 'NBA Basketball Night', 'sports',
       date_trunc('hour', now()) + interval '19 days 18 hours', 50.00, 180.00, 'USD', 'venue_002'),

      ('evt_003', 'Taylor Swift Tribute', 'concert',
       date_trunc('hour', now()) + interval '34 days 20 hours', 60.00, 150.00, 'USD', 'venue_001'),

      ('evt_004', 'Comedy Festival', 'comedy',
       date_trunc('hour', now()) + interval '39 days 19 hours', 30.00, 100.00, 'USD', 'venue_002'),

      ('evt_005', 'Chicago Bulls Night', 'sports',
       date_trunc('hour', now()) + interval '44 days 19 hours', 75.00, 220.00, 'USD', 'venue_003'),

      ('evt_006', 'Rock Music Festival', 'concert',
       date_trunc('hour', now()) + interval '70 days 18 hours', 90.00, 250.00, 'USD', 'venue_001'),

      ('evt_007', 'Stand-Up Comedy Special', 'comedy',
       date_trunc('hour', now()) + interval '80 days 20 hours', 25.00, 85.00, 'USD', 'venue_002'),

      ('evt_008', 'Basketball Championship', 'sports',
       date_trunc('hour', now()) + interval '105 days 19 hours', 100.00, 350.00, 'USD', 'venue_003'),

      ('evt_009', 'Jazz Night', 'concert',
       date_trunc('hour', now()) + interval '124 days 20 hours', 40.00, 120.00, 'USD', 'venue_001'),

      ('evt_010', 'International Comedy Tour', 'comedy',
       date_trunc('hour', now()) + interval '139 days 19 hours', 35.00, 110.00, 'USD', 'venue_002')
    ON CONFLICT (event_id) DO UPDATE SET start_time = EXCLUDED.start_time;

-- Seed ticket inventory
INSERT INTO inventory (
    event_id,
    total_tickets,
    available_tickets
) VALUES
      ('evt_gate_demo', 500, 500),
      ('evt_001', 1000, 842),
      ('evt_002', 800, 500),
      ('evt_003', 1200, 950),
      ('evt_004', 500, 350),
      ('evt_005', 1000, 700),
      ('evt_006', 1500, 1200),
      ('evt_007', 600, 400),
      ('evt_008', 2000, 1500),
      ('evt_009', 700, 550),
      ('evt_010', 900, 650)
    ON CONFLICT (event_id) DO NOTHING;

-- Restock the demo event when fewer than 100 tickets are left, so repeated demos and cloud E2E
-- runs never sell it out. Tickets already sold stay sold: total_tickets grows by the number of
-- seats added, so total_tickets - available_tickets is still the number sold.
UPDATE inventory
   SET total_tickets = total_tickets + (500 - available_tickets),
       available_tickets = 500
 WHERE event_id = 'evt_gate_demo' AND available_tickets < 100;

-- Sample held reservation for trying reservation confirmation without first calling the
-- reservation API
INSERT INTO reservations (
    reservation_id,
    event_id,
    customer_id,
    quantity,
    status,
    expires_at
) VALUES
      ('res_demo_001', 'evt_001', 'cust_001', 2, 'HELD', now() + interval '365 days')
    ON CONFLICT (reservation_id) DO NOTHING;
