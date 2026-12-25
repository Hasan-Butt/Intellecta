# Google Classroom setup

Students can connect Google Classroom under **Settings > Integrations**. Intellecta then imports their active classes and coursework due dates. Access is read-only.

Until all four variables below are set, the app runs normally and the card says the feature is not available.

## 1. Google Cloud

1. In the [Google Cloud console](https://console.cloud.google.com/), choose the project that already holds Intellecta's Google sign-in, or create one.
2. Under **APIs & Services > Library**, enable the **Google Classroom API**.
3. On the OAuth consent screen, add these two scopes:
   - `https://www.googleapis.com/auth/classroom.courses.readonly`
   - `https://www.googleapis.com/auth/classroom.coursework.me.readonly`
4. While the app's publishing status is **Testing**, add each student's Google account as a test user.
5. Under **Credentials**, create an **OAuth client ID** of type **Web application**. Add the redirect URI for each environment, exactly as in `GOOGLE_CLASSROOM_REDIRECT_URI`:
   - `http://localhost:3000/classroom/callback`
   - `https://<your frontend domain>/classroom/callback`

The redirect URI is a page of the **frontend**, not the API.

## 2. Backend environment variables

| Variable | Value |
|---|---|
| `GOOGLE_CLASSROOM_CLIENT_ID` | Client ID from step 5 |
| `GOOGLE_CLASSROOM_CLIENT_SECRET` | Client secret from step 5 |
| `GOOGLE_CLASSROOM_REDIRECT_URI` | For example `http://localhost:3000/classroom/callback` |
| `GOOGLE_CLASSROOM_TOKEN_ENCRYPTION_KEY` | 32 random bytes in base64 |

Generate the encryption key with:

```bash
openssl rand -base64 32
```

Use a different key for each environment and keep it secret. If it changes, stored connections can no longer be read and students have to press **Reconnect**. Never commit these values. The frontend needs no new variables.

## 3. Database

Hibernate creates three tables at startup: `classroom_connections`, `classroom_course_links` and `classroom_deadline_links`. No existing table changes.

## 4. Try it

1. Start both apps, sign in as a student and open **Settings > Integrations**.
2. Press **Connect** and allow both permissions. The first import runs automatically.
3. The classes appear in **Study Schedule** and in the coverage tracker's dropdown. Coursework with a due date appears there as an exam with a countdown.
4. Press **Sync now** again: nothing is duplicated.
5. Remove Intellecta at <https://myaccount.google.com/connections>, then sync: the card offers **Reconnect**.

## How the import works

- Only active classes where the user is a student are read.
- Coursework without a due date, or first seen after its due date, is skipped.
- A class with the same name as an existing course or subject joins it. An exam date the student set is kept. Otherwise the course shows its next due date.
- If a teacher moves a due date, the next sync moves it too.
- Something the student deletes in Intellecta stays deleted. Disconnecting and connecting again imports it afresh.
- Coursework that a teacher deletes stays in Intellecta until the student removes it.
- Disconnecting revokes access at Google and deletes the stored token. Imported items stay.
- Syncing happens when the student asks for it. There is no background sync.

## Troubleshooting

| What you see | Cause |
|---|---|
| "Not available on this server yet" | A variable is missing, or the encryption key is not 32 bytes in base64 (see the backend log) |
| Google shows `redirect_uri_mismatch` | The URI in Google Cloud differs from `GOOGLE_CLASSROOM_REDIRECT_URI` |
| Students must reconnect every 7 days | Google expires refresh tokens after 7 days while the app is in **Testing**. Publish it to avoid this; Google may ask to verify the app because it reads Classroom data |
| "Google refused to share your Classroom data" | The Classroom API is not enabled, or the school's administrator blocks other apps |
| "Could not be reached" on every sync | Check the backend log. `HTTP 401` on the token request means the client secret is wrong |
