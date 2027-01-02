# Reminder setup

Students can turn on a daily push notification under **Settings > Reminders**. It lists today's study blocks, due reviews and exams that are 7, 3 or 1 days away or today.

Until all three variables below are set, the app runs normally and the page says that reminders are not available.

## 1. Create the keys

```bash
npx web-push generate-vapid-keys
```

Create them once per environment and keep the private key secret. If the keys change, every student has to turn reminders off and on again.

## 2. Backend environment variables

| Variable | Value |
|---|---|
| `VAPID_PUBLIC_KEY` | Public key from step 1 |
| `VAPID_PRIVATE_KEY` | Private key from step 1. Never commit it |
| `VAPID_SUBJECT` | How push services can reach you: `mailto:you@example.com` or an `https://` address |

The frontend needs no new variables. It gets the public key from the backend.

## 3. Requirements

- The site must use HTTPS. `http://localhost` also works.
- `/service-worker.js` and `/offline.html` must be served as files, not as the app's `index.html`. Any host that serves the build folder does this.
- On iPhones and iPads, students first have to add Intellecta to their home screen.
- The backend must be allowed to call the browsers' push services. The accepted hosts are listed in `PushSender`.

## 4. Database

Hibernate creates the table `reminder_devices` at startup. No existing table changes.
