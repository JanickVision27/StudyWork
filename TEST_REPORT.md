# StudyWork QA Report

## Result

All five requested Playwright end-to-end scenarios passed. The focused backend regressions for profile updates, avatar retrieval, and OTP email template formatting also passed.

The complete Maven backend suite is **not green**: 232 tests ran, with 126 failures and 1 error. These failures are primarily existing tests that expect registration to return an immediate JWT instead of following the current OTP verification flow. One auth test also expects login before email verification. Production OTP behavior was not weakened to satisfy those outdated expectations.

## Playwright scenarios

`frontend/e2e/full-audit.spec.js` completed **5 passed, 0 failed, 0 skipped**:

1. Registration reaches the Brevo OTP verification screen.
2. Profile avatar loads from its `/uploads/...` URL; profile details save with country code `+91`, bio, and department.
3. Teacher creates a classroom and a ZIP-format assignment.
4. Student joins a classroom and submits a ZIP file.
5. AI planner generates and edits a plan, syncs it to the calendar, and task completion can be toggled.

These browser flows use deterministic API route fixtures. The backend profile and avatar behavior is separately covered by integration tests against the Spring test application.

## Fixes and targeted backend verification

- Fixed upload static-resource mapping to keep the resolved directory URI slash-terminated, allowing newly uploaded images to be served even when the directory did not exist at application startup.
- Added backend integration coverage for the profile `PUT` (including `+91`, bio, and department) and for fetching an uploaded avatar through its returned `/uploads/...` URL.
- Fixed OTP email HTML interpolation so CSS percentage values are not interpreted as Java format conversions; added a regression test.
- Made the upload integration test use a fresh, initially nonexistent directory on each run so it reliably exercises the startup edge case.

Command: `mvn -q '-Dtest=UserProfileApiTest,EmailServiceTest' test`  
Result: **3 passed, 0 failed, 0 errors**.

## Frontend validation

The standalone validation plan completed **4/4 checks**:

- Production build: passed.
- Vitest: **28 passed**.
- Playwright audit: **5 passed**.
- Development server home route: HTTP **200**.

## Scope notes

- Brevo delivery was not tested against a live service; the environment had no Brevo configuration. The OTP screen is covered in the browser fixture, and template formatting is covered by a backend unit test.
- The full backend suite's OTP-related failures remain unresolved pending updates to its test setup/expectations. This does not change the OTP verification requirement in application behavior.
