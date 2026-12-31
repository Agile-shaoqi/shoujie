import sqlite3
import sys

# A v10 templates table (before advanced repeat rules).
db = sqlite3.connect(':memory:')
db.executescript('''
CREATE TABLE templates(
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  title TEXT NOT NULL,
  category_id INTEGER NOT NULL,
  start_min INTEGER NOT NULL,
  end_min INTEGER NOT NULL,
  repeat_type TEXT NOT NULL,
  lock_mode TEXT NOT NULL,
  whitelist TEXT NOT NULL DEFAULT '',
  start_date TEXT NOT NULL,
  active INTEGER NOT NULL DEFAULT 1,
  created_at INTEGER NOT NULL,
  time_type TEXT NOT NULL DEFAULT 'RANGE',
  streak_reset INTEGER NOT NULL DEFAULT 1
);
INSERT INTO templates(title,category_id,start_min,end_min,repeat_type,lock_mode,whitelist,start_date,created_at)
VALUES('旧计划',1,540,600,'DAILY','LIGHT','','2026-01-01',1);
''')
# v11 migration statements (must stay in sync with Db.onUpgrade oldVersion < 11).
db.executescript('''
ALTER TABLE templates ADD COLUMN repeat_interval INTEGER NOT NULL DEFAULT 1;
ALTER TABLE templates ADD COLUMN repeat_weekdays INTEGER NOT NULL DEFAULT 0;
ALTER TABLE templates ADD COLUMN repeat_month_day INTEGER NOT NULL DEFAULT -1;
ALTER TABLE templates ADD COLUMN repeat_end_date TEXT NOT NULL DEFAULT '';
ALTER TABLE templates ADD COLUMN holiday_skip INTEGER NOT NULL DEFAULT 1;
ALTER TABLE templates ADD COLUMN weekend_shift INTEGER NOT NULL DEFAULT 0;
CREATE TABLE IF NOT EXISTS template_skips(
  template_id INTEGER NOT NULL,date TEXT NOT NULL,
  PRIMARY KEY(template_id, date)
);
''')
row = db.execute('''SELECT repeat_interval,repeat_weekdays,repeat_month_day,repeat_end_date,
    holiday_skip,weekend_shift,repeat_type FROM templates''').fetchone()
if row != (1, 0, -1, '', 1, 0, 'DAILY'):
    raise AssertionError('migration defaults wrong: %r' % (row,))
db.execute("INSERT INTO template_skips(template_id,date) VALUES(1,'2026-12-25')")
db.execute('''INSERT INTO templates(title,category_id,start_min,end_min,repeat_type,lock_mode,
    whitelist,start_date,created_at,repeat_interval,repeat_weekdays,repeat_month_day,
    holiday_skip,weekend_shift) VALUES('新规则',1,0,30,'WEEKLY','LIGHT','','2026-12-24',2,2,5,-1,0,1)''')
row = db.execute("SELECT repeat_interval,repeat_weekdays,repeat_month_day,holiday_skip,weekend_shift FROM templates WHERE title='新规则'").fetchone()
if row != (2, 5, -1, 0, 1):
    raise AssertionError('advanced insert wrong: %r' % (row,))
count = db.execute("SELECT COUNT(*) FROM template_skips").fetchone()[0]
if count != 1:
    raise AssertionError('skip table missing')
# v12 reminder columns (minimal legacy occurrence table first).
db.executescript('''
CREATE TABLE occurrences(id INTEGER PRIMARY KEY, title TEXT NOT NULL DEFAULT '');
INSERT INTO occurrences(id,title) VALUES(1,'旧记录');
ALTER TABLE templates ADD COLUMN remind_offsets TEXT NOT NULL DEFAULT '';
ALTER TABLE occurrences ADD COLUMN remind_offsets TEXT NOT NULL DEFAULT '';
ALTER TABLE occurrences ADD COLUMN remind_fired TEXT NOT NULL DEFAULT '';
''')
row = db.execute("SELECT remind_offsets FROM templates WHERE title='旧计划'").fetchone()
if row != ('',):
    raise AssertionError('template reminder default wrong: %r' % (row,))
row = db.execute("SELECT remind_offsets,remind_fired FROM occurrences WHERE id=1").fetchone()
if row != ('', ''):
    raise AssertionError('occurrence reminder default wrong: %r' % (row,))
# v13 session note / interruption category, interruption facts and pomodoro state.
db.executescript("""
CREATE TABLE sessions(id INTEGER PRIMARY KEY, occurrence_id INTEGER NOT NULL DEFAULT 0,
    date TEXT NOT NULL DEFAULT '', title TEXT NOT NULL DEFAULT '', lock_mode TEXT NOT NULL DEFAULT 'LIGHT',
    started_at INTEGER NOT NULL DEFAULT 0, planned_end INTEGER NOT NULL DEFAULT 0,
    accumulated INTEGER NOT NULL DEFAULT 0, segment_start INTEGER NOT NULL DEFAULT 0,
    pause_until INTEGER NOT NULL DEFAULT 0, status TEXT NOT NULL DEFAULT 'ACTIVE',
    ended_at INTEGER, end_reason TEXT);
INSERT INTO sessions(id,title) VALUES(1,'旧专注');
ALTER TABLE sessions ADD COLUMN note TEXT NOT NULL DEFAULT '';
ALTER TABLE sessions ADD COLUMN interrupt_category TEXT NOT NULL DEFAULT '';
CREATE TABLE IF NOT EXISTS interruptions(
  id INTEGER PRIMARY KEY AUTOINCREMENT, session_id INTEGER NOT NULL, occurrence_id INTEGER NOT NULL,
  date TEXT NOT NULL DEFAULT '', kind TEXT NOT NULL, category TEXT NOT NULL DEFAULT '',
  note TEXT NOT NULL DEFAULT '', ts INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS pomodoro_state(
  id INTEGER PRIMARY KEY CHECK (id=1), phase TEXT NOT NULL DEFAULT 'IDLE',
  round INTEGER NOT NULL DEFAULT 0, focus_min INTEGER NOT NULL DEFAULT 25,
  short_min INTEGER NOT NULL DEFAULT 5, long_min INTEGER NOT NULL DEFAULT 15,
  rounds_per_long INTEGER NOT NULL DEFAULT 4, phase_end INTEGER NOT NULL DEFAULT 0,
  session_id INTEGER NOT NULL DEFAULT 0, last_session_id INTEGER NOT NULL DEFAULT 0,
  occurrence_id INTEGER NOT NULL DEFAULT 0, title TEXT NOT NULL DEFAULT '',
  category_id INTEGER NOT NULL DEFAULT 0, lock_mode TEXT NOT NULL DEFAULT 'LIGHT',
  whitelist TEXT NOT NULL DEFAULT '', updated_at INTEGER NOT NULL DEFAULT 0);
""")
row = db.execute("SELECT note,interrupt_category FROM sessions WHERE id=1").fetchone()
if row != ('', ''):
    raise AssertionError('session focus defaults wrong: %r' % (row,))
db.execute("INSERT INTO interruptions(session_id,occurrence_id,kind,category,ts) VALUES(1,1,'END','DISTRACTED',1)")
if db.execute("SELECT COUNT(*) FROM interruptions").fetchone()[0] != 1:
    raise AssertionError('interruption table missing')
db.execute("INSERT INTO pomodoro_state(id,phase) VALUES(1,'IDLE')")
if db.execute("SELECT phase FROM pomodoro_state WHERE id=1").fetchone()[0] != 'IDLE':
    raise AssertionError('pomodoro table missing')

# v14 growth ledger.
db.executescript("""
CREATE TABLE IF NOT EXISTS growth_events(
  id INTEGER PRIMARY KEY AUTOINCREMENT, event_key TEXT UNIQUE NOT NULL, kind TEXT NOT NULL,
  source_id INTEGER NOT NULL, date TEXT NOT NULL, ts INTEGER NOT NULL, exp INTEGER NOT NULL,
  seconds INTEGER NOT NULL DEFAULT 0, label TEXT NOT NULL DEFAULT '');
CREATE INDEX IF NOT EXISTS idx_growth_date ON growth_events(date);
""")
db.execute("INSERT INTO growth_events(event_key,kind,source_id,date,ts,exp,seconds,label) VALUES('focus:1','focus',1,'2026-12-24',1,8,2400,'旧专注')")
db.execute("INSERT OR IGNORE INTO growth_events(event_key,kind,source_id,date,ts,exp,seconds,label) VALUES('focus:1','focus',1,'2026-12-24',1,8,2400,'旧专注')")
if db.execute("SELECT COUNT(*) FROM growth_events").fetchone()[0] != 1:
    raise AssertionError('growth event idempotency missing')
# v15 category parent.
db.executescript('''
CREATE TABLE categories(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT UNIQUE NOT NULL, created_at INTEGER NOT NULL);
INSERT INTO categories(id,name,created_at) VALUES(1,'工作',1);
ALTER TABLE categories ADD COLUMN parent_id INTEGER NOT NULL DEFAULT 0;
INSERT INTO categories(name,created_at,parent_id) VALUES('项目A',2,1);
''')
row = db.execute("SELECT parent_id FROM categories WHERE name='项目A'").fetchone()
if row != (1,):
    raise AssertionError('category parent migration wrong: %r' % (row,))
# v16 checkin goals.
db.executescript('''
CREATE TABLE checkin_goals(occurrence_id INTEGER PRIMARY KEY, target INTEGER NOT NULL DEFAULT 1, done INTEGER NOT NULL DEFAULT 0);
CREATE TABLE checkin_template_goals(template_id INTEGER PRIMARY KEY, target INTEGER NOT NULL DEFAULT 1);
INSERT INTO checkin_goals(occurrence_id,target,done) VALUES(1,8,3);
''')
row = db.execute("SELECT target,done FROM checkin_goals WHERE occurrence_id=1").fetchone()
if row != (8, 3):
    raise AssertionError('checkin goal table missing: %r' % (row,))

# v19: preset daily/weekday check-ins must remain due on public holidays.
mig = sqlite3.connect(':memory:')
mig.executescript('''
CREATE TABLE templates(
  id INTEGER PRIMARY KEY, title TEXT, repeat_type TEXT, time_type TEXT,
  holiday_skip INTEGER NOT NULL DEFAULT 1);
INSERT INTO templates(id,title,repeat_type,time_type,holiday_skip) VALUES
  (1,'旧每天打卡','DAILY','CHECKIN',1),
  (2,'旧工作日打卡','WEEKDAYS','CHECKIN',1),
  (3,'旧自定义打卡','WEEKLY','CHECKIN',1),
  (4,'旧每天计划','DAILY','RANGE',1),
  (5,'普通打卡','NONE','CHECKIN',1);
''')
# Mirrors Db.onUpgrade oldVersion < 19.
mig.execute("UPDATE templates SET holiday_skip=0 WHERE time_type='CHECKIN' "
            "AND repeat_type IN ('DAILY','WEEKDAYS') AND holiday_skip=1")
rows = dict(mig.execute('SELECT id,holiday_skip FROM templates'))
if rows != {1: 0, 2: 0, 3: 1, 4: 1, 5: 1}:
    raise AssertionError('v19 check-in holiday migration wrong: %r' % (rows,))
print('v19 check-in holiday repair passed')
print('MigrationTest passed')
