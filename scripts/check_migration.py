"""Validate the KSP-generated migration against exported schemas using SQLite."""
import json
from pathlib import Path
import re
import sqlite3

schemas = Path("app/schemas/com.me.system.SystemDatabase")
old, new = [json.loads((schemas / f"{version}.json").read_text())["database"] for version in (1, 2)]
sql = Path("app/build/generated/ksp/debug/kotlin/com/me/system/SystemDatabase_AutoMigration_1_2_Impl.kt").read_text()
db = sqlite3.connect(":memory:")
for entity in old["entities"]:
    db.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
db.execute("INSERT INTO Installation VALUES (20000, 1)")
for command in re.findall(r'connection.execSQL\("([^"]+)"\)', sql):
    db.execute(command)
assert db.execute("SELECT firstDay FROM Installation WHERE id=1").fetchone() == (20000,)
for entity in new["entities"]:
    columns = list(db.execute("PRAGMA table_info(" + entity["tableName"] + ")"))
    assert [(row[1], row[2], bool(row[3])) for row in columns] == [
        (field["columnName"], field["affinity"], field["notNull"]) for field in entity["fields"]]
    assert [row[1] for row in columns if row[5]] == entity["primaryKey"]["columnNames"]
# An RC1 row with a completed workout and an explicitly excused study day.
db.execute("INSERT INTO Day VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
           (20000, 1, 0, 0, 0, 0, "", 2, 1, "", 5, 1, 6, 2, 1, 0, "saved", ""))
sql3 = Path("app/build/generated/ksp/debug/kotlin/com/me/system/SystemDatabase_AutoMigration_2_3_Impl.kt").read_text()
for command in re.findall(r'connection.execSQL\("([^"]+)"\)', sql3):
    db.execute(command)
assert db.execute("SELECT mask, reps, reflection, work, performed FROM Day").fetchone() == (1, 5, "saved", "", -1)
assert db.execute("PRAGMA integrity_check").fetchone() == ("ok",)
print("Room 1 to 2 to 3 migration SQL preserved installation date, columns and keys")
sql4 = Path("app/build/generated/ksp/debug/kotlin/com/me/system/SystemDatabase_AutoMigration_3_4_Impl.kt").read_text()
db.execute("UPDATE Day SET work='5,4,4', performed=1")
for command in re.findall(r'connection.execSQL\("([^"]+)"\)', sql4):
    db.execute(command)
assert db.execute("SELECT mask,reps,reflection,work,performed,routine FROM Day").fetchone() == (1,5,"saved","5,4,4",1,0)
assert db.execute("PRAGMA integrity_check").fetchone() == ("ok",)
print("Room 4 preserved original routine and progress")
