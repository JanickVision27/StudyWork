// Standalone PostgreSQL test. Install @electric-sql/pglite@0.6.3 in a temporary
// prefix, then NODE_PATH=<prefix>/node_modules node --test src/test/reminderScheduler.test.js
const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync, readdirSync } = require('node:fs')
const { PGlite } = require('@electric-sql/pglite')

const main = `${__dirname}/../main`
const migrations = `${main}/resources/db/migration`
function migration(number) {
  const file = readdirSync(migrations).find(name => name.startsWith(`V${number}__`))
  return readFileSync(`${migrations}/${file}`, 'utf8')
}

test('dispatches due reminders once to eligible owners only', async t => {
  const db = new PGlite()
  t.after(() => db.close())
  await db.exec(`CREATE TABLE users (id UUID PRIMARY KEY, role VARCHAR(20), email TEXT);
    CREATE TABLE assignments (id UUID PRIMARY KEY);
    INSERT INTO users VALUES (gen_random_uuid(), 'STUDENT', 'owner@example.test'), (gen_random_uuid(), 'TEACHER', 'teacher@example.test');`)
  for (const number of [9, 18, 20, 21]) await db.exec(migration(number))
  const today = '2030-05-01', tomorrow = '2030-05-02'
  for (const [title, type, date, status = 'TODO', role = 'STUDENT'] of [
    ['today', 'SAME_DAY', today], ['tomorrow', 'DAY_BEFORE', tomorrow, 'IN_PROGRESS'],
    ['early', 'SAME_DAY', tomorrow], ['late', 'DAY_BEFORE', today],
    ['off', 'NONE', today], ['done', 'SAME_DAY', today, 'COMPLETED'],
    ['cancelled', 'DAY_BEFORE', tomorrow, 'CANCELLED'], ['teacher', 'SAME_DAY', today, 'TODO', 'TEACHER'],
  ]) {
    await db.query(`INSERT INTO study_tasks (id, student_id, title, reminder_type, due_date, status)
      SELECT gen_random_uuid(), id, $1, $2, $3, $4 FROM users WHERE role = $5`, [title, type, date, status, role])
  }
  await db.exec(`INSERT INTO study_tasks (id, title, reminder_type, due_date) VALUES
    (gen_random_uuid(), 'orphan', 'SAME_DAY', '2030-05-01')`)
  await db.exec(`INSERT INTO users VALUES (gen_random_uuid(), 'STUDENT', 'other@example.test')`)
  // Execute the production JDBC statement, translating only parameter markers.
  const source = readFileSync(`${main}/java/com/studywork/service/StudyReminderScheduler.java`, 'utf8')
  const sql = source.split('"""')[1].replace('?', '$1').replace('?', '$2')
  await db.query(sql, [today, tomorrow])
  await db.query(sql, [today, tomorrow])
  assert.deepEqual((await db.query(`SELECT DISTINCT email, type FROM notifications n
    JOIN users u ON u.id=n.user_id`)).rows, [{ email: 'owner@example.test', type: 'STUDY_REMINDER' }])
  const { rows } = await db.query(`SELECT message, role FROM notifications n JOIN users u ON u.id=n.user_id ORDER BY message`)
  assert.deepEqual(rows, [{ message: `today • ${today}`, role: 'STUDENT' }, { message: `tomorrow • ${tomorrow}`, role: 'STUDENT' }])
  assert.deepEqual((await db.query('SELECT title FROM study_tasks WHERE reminder_sent ORDER BY title')).rows,
    [{ title: 'today' }, { title: 'tomorrow' }])

  const statement = index => {
    let parameter = 0
    return source.split('"""')[index].replaceAll('?', () => `$${++parameter}`)
  }
  const claim = async () => (await db.query(statement(3), [today, tomorrow])).rows[0]
  const finish = (row, accepted, retry) => db.query(statement(5),
    [accepted, retry, row.id, row.reminder_email_key, row.reminder_email_attempts])
  const advance = () => db.exec(`UPDATE study_tasks SET reminder_email_retry_at = CURRENT_TIMESTAMP
    WHERE reminder_email_retry_at IS NOT NULL`)
  const first = await claim(), second = await claim()
  assert.deepEqual([first.title, second.title].sort(), ['today', 'tomorrow'])
  for (const row of [first, second]) assert.equal(row.email, 'owner@example.test')
  assert.equal(await claim(), undefined, 'other workers cannot take live leases or ineligible tasks')
  await finish(first, true, false)
  await finish(second, false, true)
  assert.equal(await claim(), undefined, 'failed attempts must wait for the next poll')
  for (const attempt of [2, 3]) {
    await advance()
    const retry = await claim()
    assert.equal(retry.id, second.id)
    assert.equal(retry.reminder_email_attempts, attempt)
    assert.equal(retry.reminder_email_key, second.reminder_email_key)
    await finish(retry, false, true)
  }
  await advance()
  assert.equal(await claim(), undefined, 'successful and exhausted tasks cannot be reclaimed')
  assert.deepEqual((await db.query('SELECT id FROM study_tasks WHERE reminder_email_sent')).rows, [{ id: first.id }])
  await db.query(sql, [today, tomorrow])
  assert.equal((await db.query('SELECT id FROM notifications')).rows.length, 2)

  await db.exec(`INSERT INTO users VALUES (gen_random_uuid(), 'STUDENT', NULL);
    INSERT INTO study_tasks (id, student_id, title, reminder_type, due_date)
    SELECT gen_random_uuid(), id, 'missing address', 'SAME_DAY', '2030-05-01' FROM users WHERE email IS NULL`)
  await db.query(sql, [today, tomorrow])
  const missing = await claim()
  assert.equal(missing.email, null)
  await finish(missing, false, false)
  await advance()
  assert.equal(await claim(), undefined)
  assert.equal((await db.query('SELECT id FROM notifications')).rows.length, 3)
})
