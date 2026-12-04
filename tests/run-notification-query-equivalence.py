import sqlite3
import random

random.seed(20261204)
c = sqlite3.connect(':memory:')
c.executescript('''
CREATE TABLE records(id INTEGER PRIMARY KEY,pkg TEXT,at INTEGER,removed INTEGER,ad INTEGER);
CREATE TABLE versions(id INTEGER PRIMARY KEY,rid INTEGER,at INTEGER,payload BLOB);
CREATE INDEX version_record ON versions(rid,id);
CREATE INDEX version_time ON versions(at,rid,id);
''')
c.executemany('INSERT INTO records VALUES(?,?,?,?,?)',
    ((i, 'pkg.' + str(i % 7), random.randrange(100), None, 0) for i in range(1, 51)))
c.executemany('INSERT INTO versions VALUES(?,?,?,?)',
    ((i, random.randint(1, 50), random.randint(0, 119), str(i).encode()) for i in range(1, 5001)))
select = ('SELECT r.id,r.pkg,r.at,r.removed,r.ad,v.at,v.payload '
          'FROM versions v JOIN records r ON r.id=v.rid WHERE v.at>=? AND v.at<? AND ')
old = (select + 'v.id=(SELECT id FROM versions latest WHERE latest.rid=v.rid '
       'AND latest.at>=? AND latest.at<? ORDER BY latest.id DESC LIMIT 1)')
new = (select + 'NOT EXISTS (SELECT 1 FROM versions latest WHERE latest.rid=v.rid '
       'AND latest.at>=? AND latest.at<? AND latest.id>v.id)')
order = ' ORDER BY v.at DESC,v.id DESC'
for case in range(600):
    lo = random.randint(0, 119)
    hi = random.randint(lo + 1, 121)
    args = [lo, hi, lo, hi]
    filter_pkg = case % 3 == 0
    clause = ' AND r.pkg=?' if filter_pkg else ''
    if filter_pkg:
        args.append('pkg.' + str(random.randrange(7)))
    lim = case % 2 == 0
    if lim:
        args.append(random.choice([1, 4, 40, 100]))
    tail = clause + order + (' LIMIT ?' if lim else '')
    a = c.execute(old + tail, args).fetchall()
    b = c.execute(new + tail, args).fetchall()
    if a != b:
        raise AssertionError(f'case {case}: {lo=}, {hi=}, {filter_pkg=}, {lim=}')
print('PASS 600 range/package/LIMIT scenarios; 50 rids, timestamps deliberately nonmonotone and colliding')
p = [30, 60, 30, 60]
for name, query in [('old', old), ('new', new)]:
    print(name, *[row[3] for row in c.execute('EXPLAIN QUERY PLAN ' + query + order, p)], sep=' | ')
