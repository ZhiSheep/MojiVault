#!/usr/bin/env python3
"""Exercise the date-record SQLite migrations and duplicate-create constraints on a host."""
import json
import pathlib
import re
import sqlite3
import tempfile
import threading
import uuid

source = (pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/app/moji/vault/DateRecords.java").read_text()
expressions = re.findall(r'db\.execSQL\((.*?)\);', source, re.S)
statements = ["".join(json.loads(s) for s in re.findall(r'"(?:\\.|[^"\\])*"', expr)) for expr in expressions]
def sql(prefix):
    return next(s for s in statements if s.startswith(prefix))

upgrades = {
    2: [sql("ALTER TABLE date_record ADD COLUMN time_minute")],
    3: [sql("ALTER TABLE date_record ADD COLUMN icon"), sql("ALTER TABLE date_record ADD COLUMN image_uri")],
    4: [sql("ALTER TABLE date_record ADD COLUMN kind"), sql("ALTER TABLE date_record ADD COLUMN created_at")],
    5: [sql("ALTER TABLE date_record ADD COLUMN creation_token"), sql("CREATE UNIQUE INDEX date_creation_token")],
    6: [sql("ALTER TABLE date_record ADD COLUMN display_mode")],
}
old_base = "CREATE TABLE date_record (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, anchor INTEGER NOT NULL, cycle INTEGER NOT NULL, note TEXT NOT NULL, revision TEXT NOT NULL)"

for old in range(1, 6):
    db = sqlite3.connect(":memory:")
    db.execute(old_base)
    for version in range(2, old + 1):
        for statement in upgrades[version]: db.execute(statement)
    db.execute("INSERT INTO date_record(name,anchor,cycle,note,revision) VALUES('事件',20000,2,'备注','rev')")
    if old >= 3: db.execute("UPDATE date_record SET image_uri='content://photo/1'")
    if old >= 4: db.execute("UPDATE date_record SET kind=1,created_at=123")
    for version in range(old + 1, 7):
        for statement in upgrades[version]: db.execute(statement)
    # Older installations used one global setting; each existing row inherits it.
    if old == 5: db.execute(sql("UPDATE date_record SET display_mode"), (2,))
    row = db.execute("SELECT name,cycle,note,revision,time_minute,icon,image_uri,kind,created_at,creation_token,display_mode FROM date_record").fetchone()
    assert row == ('事件',2,'备注','rev',-1,'clock','content://photo/1' if old>=3 else '',1 if old>=4 else 0,123 if old>=4 else 0,None,2 if old==5 else 0), (old,row)
    db.execute("INSERT INTO date_record(name,anchor,cycle,note,revision) VALUES('兼容旧调用',20001,0,'','rev2')")
    assert db.execute('SELECT COUNT(*) FROM date_record WHERE creation_token IS NULL').fetchone()[0] == 2
    assert db.execute("SELECT display_mode FROM date_record WHERE name='兼容旧调用'").fetchone()[0] == 0
    db.close()

with tempfile.TemporaryDirectory() as directory:
    path = str(pathlib.Path(directory) / 'date.db')
    db = sqlite3.connect(path)
    db.execute(sql("CREATE TABLE date_record")); db.execute(sql("CREATE UNIQUE INDEX date_creation_token")); db.commit(); db.close()
    token = str(uuid.uuid4())
    # As in DateRecords, write transactions serialize the token lookup and insert.
    def create(name):
        conn = sqlite3.connect(path, timeout=5, isolation_level=None)
        try:
            conn.execute('BEGIN IMMEDIATE')
            row = conn.execute('SELECT id,name FROM date_record WHERE creation_token=?', (token,)).fetchone()
            if row:
                if row[1] != name: raise ValueError('conflicting retry')
                conn.execute('COMMIT'); return row[0]
            cur = conn.execute("INSERT INTO date_record(name,anchor,cycle,note,revision,creation_token) VALUES(?,20000,0,'','rev',?)", (name,token))
            conn.execute('COMMIT'); return cur.lastrowid
        finally: conn.close()
    barrier=threading.Barrier(2); ids=[]; errors=[]
    def worker():
        try: barrier.wait(); ids.append(create('同一事件'))
        except Exception as ex: errors.append(ex)
    threads=[threading.Thread(target=worker) for _ in range(2)]
    for thread in threads: thread.start()
    for thread in threads: thread.join()
    assert not errors and len(ids)==2 and ids[0]==ids[1], (errors,ids)
    try: create('修改后的事件')
    except ValueError: pass
    else: raise AssertionError('conflicting retry unexpectedly succeeded')
    db=sqlite3.connect(path)
    assert db.execute('SELECT COUNT(*) FROM date_record').fetchone()[0]==1
    assert db.execute('SELECT name FROM date_record').fetchone()[0]=='同一事件'
    try:
        db.execute("INSERT INTO date_record(name,anchor,cycle,note,revision,creation_token) VALUES('duplicate',0,0,'','rev',?)", (token,))
    except sqlite3.IntegrityError: pass
    else: raise AssertionError('unique index did not reject a duplicate')
    db.close()
print('DateRecords migrations and duplicate-create constraints: PASS')
